package com.eliteprime.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.eliteprime.app.domain.model.HomeShelfConfigManager
import com.eliteprime.app.domain.model.HomeShelfId
import com.eliteprime.app.domain.model.HomeShelfItemConfig
import com.eliteprime.app.player.PlayerSubtitleStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferenceRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    private val _language = MutableStateFlow(getCurrentLanguage())
    val language: StateFlow<String> = _language

    private val _downloadTreeUri = MutableStateFlow(prefs.getString("download_tree_uri", null))
    val downloadTreeUri: StateFlow<String?> = _downloadTreeUri

    private val _isSecureConnectionEnabled = MutableStateFlow(prefs.getBoolean("byedpi_user_enabled", prefs.getBoolean("secure_connection_enabled", false)))
    val isSecureConnectionEnabled: StateFlow<Boolean> = _isSecureConnectionEnabled

    private val _autoPlayNextEpisode = MutableStateFlow(prefs.getBoolean("auto_play_next_episode", true))
    val autoPlayNextEpisode: StateFlow<Boolean> = _autoPlayNextEpisode

    private val _autoSkipIntroAndNext = MutableStateFlow(prefs.getBoolean("auto_skip_intro_next", true))
    val autoSkipIntroAndNext: StateFlow<Boolean> = _autoSkipIntroAndNext

    private val _autoAssignArabicSubtitle = MutableStateFlow(prefs.getBoolean("auto_assign_arabic_subtitle", false))
    val autoAssignArabicSubtitle: StateFlow<Boolean> = _autoAssignArabicSubtitle

    private val _zapAutoRevert = MutableStateFlow(prefs.getBoolean("zap_auto_revert", false))
    val zapAutoRevert: StateFlow<Boolean> = _zapAutoRevert

    private val _preventStandby = MutableStateFlow(prefs.getBoolean("prevent_standby", true))
    val preventStandby: StateFlow<Boolean> = _preventStandby

    private val _liveBufferSize = MutableStateFlow(prefs.getInt("live_buffer_size", 0)) // 0 = Auto/Default
    val liveBufferSize: StateFlow<Int> = _liveBufferSize

    private val _decoderMode = MutableStateFlow(prefs.getString("decoder_mode", "AUTO") ?: "AUTO")
    val decoderMode: StateFlow<String> = _decoderMode

    private val _subtitleStyle = MutableStateFlow(loadSubtitleStyle())
    val subtitleStyle: StateFlow<PlayerSubtitleStyle> = _subtitleStyle

    private val _playerEngineMode = MutableStateFlow(prefs.getString("player_engine_mode", "EXO") ?: "EXO")
    val playerEngineMode: StateFlow<String> = _playerEngineMode

    private val _liveStreamFormatMode = MutableStateFlow(
        normalizeLiveStreamFormatPref(prefs.getString("live_stream_format_mode", "AUTO"))
    )
    val liveStreamFormatMode: StateFlow<String> = _liveStreamFormatMode

    private val _preferredOrientation = MutableStateFlow(prefs.getString("preferred_orientation", "PORTRAIT") ?: "PORTRAIT")
    val preferredOrientation: StateFlow<String> = _preferredOrientation

    private val _hideNonArContent = MutableStateFlow(prefs.getBoolean("hide_non_ar_content", true))
    val hideNonArContent: StateFlow<Boolean> = _hideNonArContent

    private val _homeShelves = MutableStateFlow(
        HomeShelfConfigManager.deserialize(prefs.getString("home_shelves_config", null))
    )
    val homeShelves: StateFlow<List<HomeShelfItemConfig>> = _homeShelves

    private val _hasCustomHomeShelves = MutableStateFlow(prefs.contains("home_shelves_config"))
    val hasCustomHomeShelves: StateFlow<Boolean> = _hasCustomHomeShelves

    private val _userThemePreset = MutableStateFlow(prefs.getString("user_theme_preset", null))
    val userThemePreset: StateFlow<String?> = _userThemePreset

    fun setUserThemePreset(preset: String?) {
        val normalized = preset?.trim()?.lowercase()?.takeIf {
            it == "meem_classic" || it == "midnight_navy" || it == "velvet_rose" || it == "custom"
        }
        prefs.edit().apply {
            if (normalized == null) remove("user_theme_preset") else putString("user_theme_preset", normalized)
        }.apply()
        _userThemePreset.value = normalized
    }

    fun setHomeShelves(shelves: List<HomeShelfItemConfig>) {
        prefs.edit().putString("home_shelves_config", HomeShelfConfigManager.serialize(shelves)).apply()
        _homeShelves.value = shelves
        _hasCustomHomeShelves.value = true
    }

    fun toggleHomeShelf(id: HomeShelfId) {
        setHomeShelves(HomeShelfConfigManager.toggle(_homeShelves.value, id))
    }

    fun moveHomeShelfUp(id: HomeShelfId) {
        setHomeShelves(HomeShelfConfigManager.moveUp(_homeShelves.value, id))
    }

    fun moveHomeShelfDown(id: HomeShelfId) {
        setHomeShelves(HomeShelfConfigManager.moveDown(_homeShelves.value, id))
    }

    fun resetHomeShelvesToDefault() {
        prefs.edit().remove("home_shelves_config").apply()
        _homeShelves.value = HomeShelfConfigManager.defaultShelves()
        _hasCustomHomeShelves.value = false
    }

    fun setHideNonArContent(hide: Boolean) {
        prefs.edit().putBoolean("hide_non_ar_content", hide).apply()
        _hideNonArContent.value = hide
    }

    fun setPreferredOrientation(orientation: String) {
        prefs.edit().putString("preferred_orientation", orientation).apply()
        _preferredOrientation.value = orientation
    }

    private fun loadSubtitleStyle(): PlayerSubtitleStyle {
        return PlayerSubtitleStyle(
            textScale = prefs.getFloat("subtitle_text_scale", 1.0f),
            foregroundColorArgb = prefs.getInt("subtitle_text_color", 0xFFFFFFFF.toInt()),
            backgroundColorArgb = prefs.getInt("subtitle_background_color", 0x00000000)
        )
    }

    fun setSubtitleStyle(style: PlayerSubtitleStyle) {
        prefs.edit()
            .putFloat("subtitle_text_scale", style.textScale)
            .putInt("subtitle_text_color", style.foregroundColorArgb)
            .putInt("subtitle_background_color", style.backgroundColorArgb)
            .apply()
        _subtitleStyle.value = style
    }

    fun getLastSyncTimestamp(): Long = prefs.getLong("last_sync_timestamp", 0L)

    fun setLastSyncTimestamp(timestamp: Long) {
        prefs.edit().putLong("last_sync_timestamp", timestamp).apply()
    }

    fun isLiveCatalogPrunedV1(): Boolean = prefs.getBoolean("live_catalog_pruned_v1", false)

    fun setLiveCatalogPrunedV1(pruned: Boolean) {
        prefs.edit().putBoolean("live_catalog_pruned_v1", pruned).apply()
    }

    private fun getCurrentLanguage(): String {
        // 1. Check SharedPreferences first (Manual user override from Settings)
        val saved = prefs.getString("app_language", null)
        if (!saved.isNullOrBlank()) return saved

        // 2. Default to English unless user manually switches to Arabic in Settings
        return "en"
    }

    fun setLanguage(lang: String) {
        // Save manually to SharedPreferences
        prefs.edit().putString("app_language", lang).apply()
        
        // Update System/AppCompat
        val appLocale: LocaleListCompat = LocaleListCompat.forLanguageTags(lang)
        AppCompatDelegate.setApplicationLocales(appLocale)
        
        // Update StateFlow
        _language.value = lang
    }

    fun setDownloadTreeUri(uri: String?) {
        prefs.edit().putString("download_tree_uri", uri).apply()
        _downloadTreeUri.value = uri
    }

    fun setSecureConnectionEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean("byedpi_user_enabled", enabled)
            .putBoolean("secure_connection_enabled", enabled)
            .apply()
        _isSecureConnectionEnabled.value = enabled
    }

    fun setAutoPlayNextEpisode(enabled: Boolean) {
        prefs.edit().putBoolean("auto_play_next_episode", enabled).apply()
        _autoPlayNextEpisode.value = enabled
    }

    fun setAutoSkipIntroAndNext(enabled: Boolean) {
        prefs.edit().putBoolean("auto_skip_intro_next", enabled).apply()
        _autoSkipIntroAndNext.value = enabled
    }

    fun setAutoAssignArabicSubtitle(enabled: Boolean) {
        prefs.edit().putBoolean("auto_assign_arabic_subtitle", enabled).apply()
        _autoAssignArabicSubtitle.value = enabled
    }

    fun setZapAutoRevert(enabled: Boolean) {
        prefs.edit().putBoolean("zap_auto_revert", enabled).apply()
        _zapAutoRevert.value = enabled
    }

    fun setPreventStandby(enabled: Boolean) {
        prefs.edit().putBoolean("prevent_standby", enabled).apply()
        _preventStandby.value = enabled
    }

    fun setLiveBufferSize(sizeMs: Int) {
        prefs.edit().putInt("live_buffer_size", sizeMs).apply()
        _liveBufferSize.value = sizeMs
    }

    fun setDecoderMode(mode: String) {
        prefs.edit().putString("decoder_mode", mode).apply()
        _decoderMode.value = mode
    }

    fun setPlayerEngineMode(mode: String) {
        prefs.edit().putString("player_engine_mode", mode).apply()
        _playerEngineMode.value = mode
    }

    fun setLiveStreamFormatMode(mode: String) {
        val normalized = normalizeLiveStreamFormatPref(mode)
        prefs.edit().putString("live_stream_format_mode", normalized).apply()
        _liveStreamFormatMode.value = normalized
    }

    private fun normalizeLiveStreamFormatPref(raw: String?): String = when (raw?.trim()?.uppercase()) {
        "HLS" -> "HLS"
        "M3U8" -> "M3U8"
        "MPEG_TS", "TS" -> "MPEG_TS"
        else -> "AUTO"
    }

    fun getLastUpdateCheckTimestamp(): Long = prefs.getLong("last_update_check_timestamp", 0L)

    fun setLastUpdateCheckTimestamp(timestamp: Long) {
        prefs.edit().putLong("last_update_check_timestamp", timestamp).apply()
    }

    fun getCachedGenres(type: String): String? = prefs.getString("cached_genres_$type", null)

    fun setCachedGenres(type: String, json: String) {
        prefs.edit().putString("cached_genres_$type", json).apply()
    }

    fun applySavedLocale() {
        val currentLang = getCurrentLanguage()
        _language.value = currentLang
        
        // Sync AppCompatDelegate with our manual preference if they differ or if system is empty
        val systemLocales = AppCompatDelegate.getApplicationLocales()
        if (systemLocales.isEmpty || systemLocales.get(0)?.language != currentLang) {
            val appLocale: LocaleListCompat = LocaleListCompat.forLanguageTags(currentLang)
            AppCompatDelegate.setApplicationLocales(appLocale)
        }
    }
}
