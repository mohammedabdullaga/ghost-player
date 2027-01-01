package com.eliteprime.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.LiveStream_
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Movie_
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.local.entity.Series_
import com.eliteprime.app.domain.model.ProfileHistoryRecord
import com.eliteprime.app.domain.model.UserProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import io.objectbox.BoxStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages Netflix-style local household profiles with per-profile Watchlist (favorites),
 * Watch History / Continue Watching, Theme preset, optional 4-digit PIN lock, and Kids Mode.
 */
@Singleton
class ProfileRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val boxStore: BoxStore,
    private val preferenceRepository: PreferenceRepository
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val _profiles = MutableStateFlow<List<UserProfile>>(emptyList())
    val profiles: StateFlow<List<UserProfile>> = _profiles.asStateFlow()

    private val _activeProfile = MutableStateFlow(UserProfile.defaultMain())
    val activeProfile: StateFlow<UserProfile> = _activeProfile.asStateFlow()

    private val _askProfileOnLaunch = MutableStateFlow(
        prefs.getBoolean(KEY_ASK_ON_LAUNCH, true)
    )
    val askProfileOnLaunch: StateFlow<Boolean> = _askProfileOnLaunch.asStateFlow()

    private val _hasSelectedProfileThisSession = MutableStateFlow(false)
    val hasSelectedProfileThisSession: StateFlow<Boolean> =
        _hasSelectedProfileThisSession.asStateFlow()

    init {
        val loaded = loadOrSeedProfiles()
        val savedActiveId = prefs.getString(KEY_ACTIVE_PROFILE_ID, UserProfile.DEFAULT_MAIN_ID)
        val initialActive = loaded.firstOrNull { it.id == savedActiveId } ?: loaded.first()
        _profiles.value = loaded
        _activeProfile.value = initialActive

        // Apply active profile's saved theme preset on startup
        if (initialActive.themePreset != preferenceRepository.userThemePreset.value) {
            preferenceRepository.setUserThemePreset(initialActive.themePreset)
        }
    }

    private fun loadOrSeedProfiles(): List<UserProfile> {
        val raw = prefs.getString(KEY_PROFILES_JSON, null)
        if (!raw.isNullOrBlank()) {
            val decoded = runCatching {
                json.decodeFromString<List<UserProfile>>(raw)
                    .map { it.sanitized() }
                    .distinctBy { it.id }
            }.getOrNull()
            if (!decoded.isNullOrEmpty()) {
                return decoded
            }
        }

        // First run: seed Main profile (inheriting existing theme & ObjectBox favorites) + Kids profile
        val existingLiveFavs = runCatching {
            boxStore.boxFor(LiveStream::class.java)
                .query(LiveStream_.isFavorite.equal(true))
                .build().use { it.find().map { ch -> ch.id } }
        }.getOrDefault(emptyList())

        val existingMovieFavs = runCatching {
            boxStore.boxFor(Movie::class.java)
                .query(Movie_.isFavorite.equal(true))
                .build().use { it.find().map { m -> m.id } }
        }.getOrDefault(emptyList())

        val existingSeriesFavs = runCatching {
            boxStore.boxFor(Series::class.java)
                .query(Series_.isFavorite.equal(true))
                .build().use { it.find().map { s -> s.id } }
        }.getOrDefault(emptyList())

        val seeded = listOf(
            UserProfile.defaultMain(
                themePreset = preferenceRepository.userThemePreset.value,
                favoriteLiveIds = existingLiveFavs,
                favoriteMovieIds = existingMovieFavs,
                favoriteSeriesIds = existingSeriesFavs
            ),
            UserProfile.defaultKids()
        )
        persistProfilesLocked(seeded)
        prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, UserProfile.DEFAULT_MAIN_ID).apply()
        return seeded
    }

    private fun persistProfilesLocked(list: List<UserProfile>) {
        runCatching {
            val serialized = json.encodeToString(list)
            prefs.edit().putString(KEY_PROFILES_JSON, serialized).apply()
        }.onFailure { e ->
            Log.e(TAG, "Failed to persist profiles", e)
        }
    }

    fun setAskProfileOnLaunch(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ASK_ON_LAUNCH, enabled).apply()
        _askProfileOnLaunch.value = enabled
    }

    fun markProfileSelectedForSession() {
        _hasSelectedProfileThisSession.value = true
    }

    fun selectProfile(profileId: String): UserProfile? {
        val target: UserProfile
        synchronized(lock) {
            val currentList = _profiles.value
            val found = currentList.firstOrNull { it.id == profileId } ?: return null
            target = found
            _activeProfile.value = target
            prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, target.id).apply()
        }
        _hasSelectedProfileThisSession.value = true

        // Apply profile's theme preset globally
        preferenceRepository.setUserThemePreset(target.themePreset)

        // Sync ObjectBox isFavorite flags to reflect the selected profile's Watchlist
        scope.launch {
            syncObjectBoxFavoritesToProfile(target)
        }
        return target
    }

    fun createProfile(
        name: String,
        avatarKey: String,
        avatarColorHex: String,
        isKids: Boolean,
        rawPin: String? = null,
        themePreset: String? = null
    ): UserProfile? {
        synchronized(lock) {
            val current = _profiles.value
            if (current.size >= UserProfile.MAX_PROFILES) return null
            val pinHash = if (!rawPin.isNullOrBlank()) UserProfile.hashPin(rawPin) else ""
            val created = UserProfile(
                id = "profile_${UUID.randomUUID().toString().take(8)}",
                name = name,
                avatarKey = avatarKey,
                avatarColorHex = avatarColorHex,
                isKids = isKids,
                pinHash = pinHash,
                themePreset = themePreset,
                createdAtMs = System.currentTimeMillis()
            ).sanitized()
            val updated = current + created
            _profiles.value = updated
            persistProfilesLocked(updated)
            return created
        }
    }

    fun updateProfile(
        profileId: String,
        name: String,
        avatarKey: String,
        avatarColorHex: String,
        isKids: Boolean,
        newRawPin: String? = null,
        clearPin: Boolean = false,
        themePreset: String? = null
    ): UserProfile? {
        val updatedActive: UserProfile?
        val updatedProfile: UserProfile
        synchronized(lock) {
            val current = _profiles.value
            val existing = current.firstOrNull { it.id == profileId } ?: return null
            val nextPinHash = when {
                clearPin -> ""
                !newRawPin.isNullOrBlank() -> UserProfile.hashPin(newRawPin).ifBlank { existing.pinHash }
                else -> existing.pinHash
            }
            updatedProfile = existing.copy(
                name = name,
                avatarKey = avatarKey,
                avatarColorHex = avatarColorHex,
                isKids = if (existing.isDefaultMain()) false else isKids,
                pinHash = nextPinHash,
                themePreset = themePreset
            ).sanitized()
            val nextList = current.map { if (it.id == profileId) updatedProfile else it }
            _profiles.value = nextList
            persistProfilesLocked(nextList)
            updatedActive = if (_activeProfile.value.id == profileId) {
                _activeProfile.value = updatedProfile
                updatedProfile
            } else {
                null
            }
        }
        if (updatedActive != null) {
            preferenceRepository.setUserThemePreset(updatedActive.themePreset)
        }
        return updatedProfile
    }

    fun deleteProfile(profileId: String): Boolean {
        val switchedTo: UserProfile?
        synchronized(lock) {
            val current = _profiles.value
            if (current.size <= 1) return false
            val target = current.firstOrNull { it.id == profileId } ?: return false
            if (target.isDefaultMain()) return false
            val nextList = current.filterNot { it.id == profileId }
            _profiles.value = nextList
            persistProfilesLocked(nextList)
            switchedTo = if (_activeProfile.value.id == profileId) {
                val fallback = nextList.first()
                _activeProfile.value = fallback
                prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, fallback.id).apply()
                fallback
            } else {
                null
            }
        }
        if (switchedTo != null) {
            preferenceRepository.setUserThemePreset(switchedTo.themePreset)
            scope.launch { syncObjectBoxFavoritesToProfile(switchedTo) }
        }
        return true
    }

    /**
     * Called when the user changes their theme in Settings so the active profile remembers it.
     */
    fun syncActiveProfileTheme(themePreset: String?) {
        synchronized(lock) {
            val active = _activeProfile.value
            val normalized = themePreset?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            if (active.themePreset == normalized) return
            val updated = active.copy(themePreset = normalized).sanitized()
            val nextList = _profiles.value.map { if (it.id == active.id) updated else it }
            _profiles.value = nextList
            _activeProfile.value = updated
            persistProfilesLocked(nextList)
        }
    }

    /**
     * Records a favorite toggle (`live`, `movie`, or `series`) into the currently active profile.
     */
    fun recordFavoriteChange(contentType: String, itemId: Long, isFavorite: Boolean) {
        if (itemId <= 0L) return
        synchronized(lock) {
            val active = _activeProfile.value
            val updated = when (contentType.trim().lowercase()) {
                TYPE_LIVE -> active.copy(
                    favoriteLiveIds = updateIdList(active.favoriteLiveIds, itemId, isFavorite)
                )
                TYPE_MOVIE, "vod" -> active.copy(
                    favoriteMovieIds = updateIdList(active.favoriteMovieIds, itemId, isFavorite)
                )
                TYPE_SERIES -> active.copy(
                    favoriteSeriesIds = updateIdList(active.favoriteSeriesIds, itemId, isFavorite)
                )
                else -> return
            }
            val nextList = _profiles.value.map { if (it.id == active.id) updated else it }
            _profiles.value = nextList
            _activeProfile.value = updated
            persistProfilesLocked(nextList)
        }
    }

    fun upsertHistoryRecord(record: ProfileHistoryRecord) {
        synchronized(lock) {
            val active = _activeProfile.value
            val filtered = active.historyRecords.filterNot {
                it.streamId == record.streamId && isSameType(it.type, record.type)
            }
            val updatedRecords = (listOf(record) + filtered)
                .sortedByDescending { it.lastPlayedAt }
                .take(UserProfile.MAX_HISTORY_RECORDS)
            val updated = active.copy(historyRecords = updatedRecords)
            val nextList = _profiles.value.map { if (it.id == active.id) updated else it }
            _profiles.value = nextList
            _activeProfile.value = updated
            persistProfilesLocked(nextList)
        }
    }

    fun findActiveHistoryRecord(streamId: Long, type: String): ProfileHistoryRecord? {
        return _activeProfile.value.historyRecords.firstOrNull {
            it.streamId == streamId && isSameType(it.type, type)
        }
    }

    fun deleteActiveHistoryRecord(streamId: Long, type: String) {
        synchronized(lock) {
            val active = _activeProfile.value
            val updatedRecords = active.historyRecords.filterNot {
                it.streamId == streamId && isSameType(it.type, type)
            }
            if (updatedRecords.size == active.historyRecords.size) return
            val updated = active.copy(historyRecords = updatedRecords)
            val nextList = _profiles.value.map { if (it.id == active.id) updated else it }
            _profiles.value = nextList
            _activeProfile.value = updated
            persistProfilesLocked(nextList)
        }
    }

    fun clearActiveHistoryRecords() {
        synchronized(lock) {
            val active = _activeProfile.value
            if (active.historyRecords.isEmpty()) return
            val updated = active.copy(historyRecords = emptyList())
            val nextList = _profiles.value.map { if (it.id == active.id) updated else it }
            _profiles.value = nextList
            _activeProfile.value = updated
            persistProfilesLocked(nextList)
        }
    }

    private fun isSameType(a: String, b: String): Boolean {
        if (a == b) return true
        return (a == "series" || a == "series_episode") && (b == "series" || b == "series_episode")
    }

    private fun updateIdList(list: List<Long>, id: Long, add: Boolean): List<Long> =
        if (add) (list + id).distinct() else list.filterNot { it == id }

    /**
     * Rewrites `isFavorite` flags on ObjectBox LiveStream, Movie, and Series entities
     * to match [profile]'s isolated Watchlist.
     */
    private fun syncObjectBoxFavoritesToProfile(profile: UserProfile) {
        runCatching {
            val liveBox = boxStore.boxFor(LiveStream::class.java)
            val targetLive = profile.favoriteLiveIds.toHashSet()
            val liveUpdates = mutableListOf<LiveStream>()
            liveBox.query(LiveStream_.isFavorite.equal(true)).build().use { it.find() }
                .forEach { ch ->
                    if (ch.id !in targetLive) {
                        ch.isFavorite = false
                        liveUpdates.add(ch)
                    }
                }
            targetLive.forEach { id ->
                val ch = liveBox.get(id)
                if (ch != null && !ch.isFavorite) {
                    ch.isFavorite = true
                    liveUpdates.add(ch)
                }
            }
            if (liveUpdates.isNotEmpty()) liveBox.put(liveUpdates)
        }.onFailure { Log.e(TAG, "Failed syncing Live favorites for profile", it) }

        runCatching {
            val movieBox = boxStore.boxFor(Movie::class.java)
            val targetMovies = profile.favoriteMovieIds.toHashSet()
            val movieUpdates = mutableListOf<Movie>()
            movieBox.query(Movie_.isFavorite.equal(true)).build().use { it.find() }
                .forEach { m ->
                    if (m.id !in targetMovies) {
                        m.isFavorite = false
                        movieUpdates.add(m)
                    }
                }
            targetMovies.forEach { id ->
                val m = movieBox.get(id)
                if (m != null && !m.isFavorite) {
                    m.isFavorite = true
                    movieUpdates.add(m)
                }
            }
            if (movieUpdates.isNotEmpty()) movieBox.put(movieUpdates)
        }.onFailure { Log.e(TAG, "Failed syncing Movie favorites for profile", it) }

        runCatching {
            val seriesBox = boxStore.boxFor(Series::class.java)
            val targetSeries = profile.favoriteSeriesIds.toHashSet()
            val seriesUpdates = mutableListOf<Series>()
            seriesBox.query(Series_.isFavorite.equal(true)).build().use { it.find() }
                .forEach { s ->
                    if (s.id !in targetSeries) {
                        s.isFavorite = false
                        seriesUpdates.add(s)
                    }
                }
            targetSeries.forEach { id ->
                val s = seriesBox.get(id)
                if (s != null && !s.isFavorite) {
                    s.isFavorite = true
                    seriesUpdates.add(s)
                }
            }
            if (seriesUpdates.isNotEmpty()) seriesBox.put(seriesUpdates)
        }.onFailure { Log.e(TAG, "Failed syncing Series favorites for profile", it) }

        runCatching { boxStore.closeThreadResources() }
    }

    companion object {
        private const val TAG = "ProfileRepository"
        private const val PREFS_NAME = "meem_profiles_prefs"
        private const val KEY_PROFILES_JSON = "profiles_json_v1"
        private const val KEY_ACTIVE_PROFILE_ID = "active_profile_id_v1"
        private const val KEY_ASK_ON_LAUNCH = "ask_profile_on_launch_v1"

        const val TYPE_LIVE = "live"
        const val TYPE_MOVIE = "movie"
        const val TYPE_SERIES = "series"
    }
}
