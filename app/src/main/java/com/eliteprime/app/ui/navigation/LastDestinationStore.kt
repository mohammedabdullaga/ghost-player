package com.eliteprime.app.ui.navigation

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import com.eliteprime.app.data.local.entity.Episode
import com.eliteprime.app.data.local.entity.Episode_
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.local.entity.XtreamAccount
import com.eliteprime.app.data.local.entity.XtreamAccount_
import dagger.hilt.android.qualifiers.ApplicationContext
import io.objectbox.BoxStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure, framework-independent snapshot of a navigation destination used for
 * mapping, sanitizing, and JVM unit testing.
 */
internal data class NavDestinationSnapshot(
    val routeTemplate: String,
    val args: Map<String, Any?> = emptyMap()
)

/**
 * Persists and restores the user's last meaningful non-streaming destination across app restarts
 * (Netflix-style resume to detail / brand / browse screen without ever auto-starting playback).
 *
 * Key guarantees:
 * 1. Never saves or restores fullscreen player (`player/...`) routes — maps movie playback to
 *    `movie_details/{id}`, series playback to `series_details/{seriesId}`, and live/catch-up
 *    playback to the originating non-streaming screen.
 * 2. Suppresses auto-preview live streaming on cold-restored `live` and `brand_catalog/{brandKey}`
 *    screens so opening the app never consumes bandwidth until the user explicitly picks a channel.
 * 3. Uses a short back-exit grace window ([BACK_COMMIT_DELAY_MS]) when popping back toward Home
 *    so closing the app via rapid Back → Back → Exit preserves the movie/series/brand card the
 *    user was just on, while genuinely staying on a parent screen commits after the window elapses.
 */
@Singleton
class LastDestinationStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val boxStore: BoxStore
) {
    companion object {
        private const val TAG = "LastDestinationStore"
        private const val PREFS_NAME = "last_destination_prefs"
        private const val KEY_LAST_ROUTE = "last_safe_route"
        private const val KEY_ACCOUNT_ID = "last_account_id"
        private const val KEY_SAVED_AT_MS = "last_saved_at_ms"

        const val BOOTSTRAP_ROUTE = "launch_bootstrap"

        /**
         * When the user presses Back repeatedly to exit the app (e.g. Player -> Movie Details ->
         * Movies -> Exit Dialog -> Exit), holding the deeper screen for this window prevents the
         * rapid back-pops from overwriting the movie/brand card with `home` before the app closes.
         */
        internal const val BACK_COMMIT_DELAY_MS = 8_000L

        private val STATIC_SAFE_ROUTES = setOf(
            "home",
            "movies",
            "series",
            "live",
            "catchup",
            "radar",
            "trending",
            "my_area",
            "favorites",
            "continue_watching",
            "downloads",
            "settings"
        )

        internal fun encodeRouteSegment(value: String): String {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
        }

        internal fun routeDepth(route: String?): Int {
            val r = route?.trim().orEmpty()
            return when {
                r.isEmpty() || r == "home" || r == "login" || r == "onboarding" || r == BOOTSTRAP_ROUTE -> 0
                r.startsWith("movie_details/") || r.startsWith("series_details/") -> 3
                r.startsWith("brand_catalog/") ||
                    r.startsWith("brand_movies/") ||
                    r.startsWith("brand_series/") ||
                    r.startsWith("vod_category_detail/") ||
                    r.startsWith("movie_category_detail/") ||
                    r.startsWith("series_category_detail/") -> 2
                else -> 1
            }
        }

        /**
         * Maps any navigation snapshot (including `player/...`) to a concrete, non-streaming route
         * safe to persist. Returns `null` for routes that must never be persisted (e.g. `login`).
         */
        internal fun resolveSafeRoute(
            current: NavDestinationSnapshot,
            previousSafeRoute: String?,
            resolveSeriesIdForEpisode: (Long) -> Long? = { null }
        ): String? {
            val template = current.routeTemplate.trim()
            if (template.isEmpty() || template == "login" || template == "onboarding" || template == BOOTSTRAP_ROUTE) return null

            if (template in STATIC_SAFE_ROUTES) {
                return template
            }

            if (template == "my_area?tab={tab}") {
                val tab = current.args["tab"] as? String
                return if (tab == "continue_watching") "my_area?tab=continue_watching" else "my_area"
            }

            if (template.startsWith("movie_details/")) {
                val id = current.args.longArg("id")
                return if (id > 0L) "movie_details/$id" else null
            }

            if (template.startsWith("series_details/")) {
                val id = current.args.longArg("id")
                return if (id > 0L) "series_details/$id" else null
            }

            if (template.startsWith("brand_catalog/")) {
                val brandKey = (current.args["brandKey"] as? String)?.trim().orEmpty()
                return if (brandKey.isNotEmpty()) "brand_catalog/${encodeRouteSegment(brandKey)}" else null
            }

            if (template.startsWith("brand_movies/")) {
                val brandId = (current.args["brandId"] as? String)?.trim().orEmpty()
                return if (brandId.isNotEmpty()) "brand_movies/${encodeRouteSegment(brandId)}" else null
            }

            if (template.startsWith("brand_series/")) {
                val brandId = (current.args["brandId"] as? String)?.trim().orEmpty()
                return if (brandId.isNotEmpty()) "brand_series/${encodeRouteSegment(brandId)}" else null
            }

            if (template.startsWith("vod_category_detail/")) {
                val type = (current.args["type"] as? String)?.trim().orEmpty()
                val catId = (current.args["catId"] as? String)?.trim().orEmpty()
                val catName = (current.args["catName"] as? String)?.trim().orEmpty()
                return if (type.isNotEmpty() && catId.isNotEmpty()) {
                    "vod_category_detail/${encodeRouteSegment(type)}/${encodeRouteSegment(catId)}/${encodeRouteSegment(catName.ifEmpty { catId })}"
                } else {
                    null
                }
            }

            if (template.startsWith("movie_category_detail/")) {
                val catId = (current.args["catId"] as? String)?.trim().orEmpty()
                val catName = (current.args["catName"] as? String)?.trim().orEmpty()
                return if (catId.isNotEmpty()) {
                    "movie_category_detail/${encodeRouteSegment(catId)}/${encodeRouteSegment(catName.ifEmpty { catId })}"
                } else {
                    null
                }
            }

            if (template.startsWith("series_category_detail/")) {
                val catId = (current.args["catId"] as? String)?.trim().orEmpty()
                val catName = (current.args["catName"] as? String)?.trim().orEmpty()
                return if (catId.isNotEmpty()) {
                    "series_category_detail/${encodeRouteSegment(catId)}/${encodeRouteSegment(catName.ifEmpty { catId })}"
                } else {
                    null
                }
            }

            if (template.startsWith("search")) {
                val query = (current.args["query"] as? String).orEmpty()
                val filter = (current.args["filter"] as? String)?.ifBlank { "ALL" } ?: "ALL"
                return "search?query=${encodeRouteSegment(query)}&filter=${encodeRouteSegment(filter)}"
            }

            if (template.startsWith("player/")) {
                val id = current.args.longArg("id")
                val type = (current.args["type"] as? String)?.lowercase().orEmpty()
                val from = (current.args["from"] as? String)?.lowercase().orEmpty()

                return when (type) {
                    "movie" -> if (id > 0L) "movie_details/$id" else (previousSafeRoute ?: "movies")
                    "series" -> {
                        if (previousSafeRoute != null && previousSafeRoute.startsWith("series_details/")) {
                            previousSafeRoute
                        } else {
                            val resolvedSeriesId = if (id > 0L) resolveSeriesIdForEpisode(id) else null
                            if (resolvedSeriesId != null && resolvedSeriesId > 0L) {
                                "series_details/$resolvedSeriesId"
                            } else {
                                previousSafeRoute ?: "series"
                            }
                        }
                    }
                    "catchup" -> "catchup"
                    "live" -> {
                        when {
                            previousSafeRoute != null && previousSafeRoute != "home" -> previousSafeRoute
                            from == "radar" -> "radar"
                            from == "live_guide" || from == "live_preview" || from == "live_portrait" -> "live"
                            else -> "home"
                        }
                    }
                    else -> previousSafeRoute ?: "home"
                }
            }

            return null
        }

        /**
         * Normalizes and validates a persisted route for the current device form factor (TV vs Mobile).
         * Strictly rejects `login`, `home`, `launch_bootstrap`, and any `player/...` route.
         */
        internal fun sanitizeForRestore(route: String?, isTv: Boolean): String? {
            val trimmed = route?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            if (trimmed == "login" ||
                trimmed == "onboarding" ||
                trimmed == "home" ||
                trimmed == BOOTSTRAP_ROUTE ||
                trimmed.startsWith("player/")
            ) {
                return null
            }

            if (isTv) {
                if (trimmed == "my_area?tab=continue_watching") return "continue_watching"
                if (trimmed == "my_area" || trimmed == "favorites") return "trending"
                if (trimmed.startsWith("vod_category_detail/")) {
                    val parts = trimmed.split("/")
                    if (parts.size >= 4) {
                        val type = parts[1]
                        val catId = parts[2]
                        val catName = parts.drop(3).joinToString("/")
                        return if (type == "series") {
                            "series_category_detail/$catId/$catName"
                        } else {
                            "movie_category_detail/$catId/$catName"
                        }
                    }
                    return null
                }
            }

            val isKnownPrefix = trimmed in STATIC_SAFE_ROUTES ||
                trimmed.startsWith("movie_details/") ||
                trimmed.startsWith("series_details/") ||
                trimmed.startsWith("brand_catalog/") ||
                trimmed.startsWith("brand_movies/") ||
                trimmed.startsWith("brand_series/") ||
                trimmed.startsWith("vod_category_detail/") ||
                trimmed.startsWith("movie_category_detail/") ||
                trimmed.startsWith("series_category_detail/") ||
                trimmed.startsWith("my_area?tab=") ||
                trimmed.startsWith("search")

            return if (isKnownPrefix) trimmed else null
        }

        /**
         * Returns `true` when moving back toward a shallower screen (or returning to `home` from
         * any content screen) should be deferred by [BACK_COMMIT_DELAY_MS] so that rapid
         * Back → Back → Exit preserves the deeper movie/series/brand card instead of overwriting
         * it with `home` or a parent tab.
         */
        internal fun shouldDeferBackCommit(
            currentCommittedRoute: String?,
            newSafeRoute: String,
            isBackPop: Boolean
        ): Boolean {
            if (currentCommittedRoute.isNullOrBlank() || currentCommittedRoute == newSafeRoute) return false
            if (currentCommittedRoute == "settings" && newSafeRoute == "home") return false
            if (isBackPop) return true
            // Extra safety net: even if a NavController pop/recreation was not recognized as a pop,
            // returning straight to `home` from a deeper content screen still uses the grace window.
            if (newSafeRoute == "home" && routeDepth(currentCommittedRoute) > 0) return true
            return false
        }

        /**
         * Returns `true` for routes that normally auto-start a live preview stream on mount and
         * therefore must have auto-preview suppressed when restored on cold app launch.
         */
        internal fun requiresAutoPreviewSuppression(route: String): Boolean {
            return route == "live" || route.startsWith("brand_catalog/")
        }

        private fun Map<String, Any?>.longArg(key: String): Long {
            val raw = this[key] ?: return 0L
            return when (raw) {
                is Long -> raw
                is Int -> raw.toLong()
                is String -> raw.toLongOrNull() ?: 0L
                else -> 0L
            }
        }

        private fun Bundle?.toArgMap(): Map<String, Any?> {
            if (this == null) return emptyMap()
            val result = HashMap<String, Any?>(keySet().size)
            for (key in keySet()) {
                @Suppress("DEPRECATION")
                result[key] = get(key)
            }
            return result
        }
    }

    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var pendingBackCommitJob: Job? = null

    @Volatile
    private var lastCommittedRoute: String? = null

    // Tracks NavBackStackEntry.id chain for the active Activity's NavHostController
    private val observedEntryIds = mutableListOf<String>()

    // One-shot guard preventing Live TV / Brand Catalog from auto-streaming when cold-restored
    private val suppressNextAutoPreview = AtomicBoolean(false)

    private fun getActiveAccountId(): Long {
        return runCatching {
            boxStore.boxFor(XtreamAccount::class.java)
                .query()
                .equal(XtreamAccount_.isActive, true)
                .build()
                .use { it.findFirst()?.id ?: 0L }
        }.getOrDefault(0L)
    }

    private fun resolveSeriesIdForEpisode(episodeId: Long): Long? {
        return runCatching {
            val epBox = boxStore.boxFor(Episode::class.java)
            val ep = epBox.get(episodeId)
                ?: epBox.query().equal(Episode_.streamId, episodeId).build().use { it.findFirst() }
            ep?.seriesId?.takeIf { it > 0L }
        }.getOrNull()
    }

    private fun persistRoute(route: String) {
        val accountId = getActiveAccountId()
        if (accountId <= 0L) return
        lastCommittedRoute = route
        prefs.edit()
            .putString(KEY_LAST_ROUTE, route)
            .putLong(KEY_ACCOUNT_ID, accountId)
            .putLong(KEY_SAVED_AT_MS, System.currentTimeMillis())
            .apply()
        Log.d(TAG, "Saved last destination: $route (accountId=$accountId)")
    }

    /**
     * Resets per-Activity NavBackStackEntry tracking so relaunching MainActivity within the same
     * Android process never carries stale entry IDs from a previously finished Activity.
     */
    fun resetSessionTracking() {
        cancelPendingBackCommit()
        observedEntryIds.clear()
    }

    /**
     * Seeds the in-memory backstack ID list immediately after cold-launch bootstrap completes so
     * pressing Back from the restored screen to `home` is always recognized as a Back pop.
     */
    fun seedInitialStack(
        previousEntry: NavBackStackEntry?,
        currentEntry: NavBackStackEntry?,
        committedRoute: String? = null
    ) {
        cancelPendingBackCommit()
        observedEntryIds.clear()
        if (previousEntry != null) {
            observedEntryIds.add(previousEntry.id)
        }
        if (currentEntry != null && observedEntryIds.lastOrNull() != currentEntry.id) {
            observedEntryIds.add(currentEntry.id)
        }
        if (!committedRoute.isNullOrBlank()) {
            lastCommittedRoute = committedRoute
        }
    }

    /**
     * Records a navigation transition observed from [NavController].
     */
    fun onDestinationChanged(
        currentEntry: NavBackStackEntry?,
        previousEntry: NavBackStackEntry?
    ) {
        if (currentEntry == null) return
        val template = currentEntry.destination.route ?: return
        if (template == BOOTSTRAP_ROUTE || template == "onboarding") return

        if (template == "login") {
            observedEntryIds.clear()
            clear()
            return
        }

        val currentId = currentEntry.id
        val prevId = previousEntry?.id
        val existingIndex = observedEntryIds.indexOf(currentId)
        val isBackPop = existingIndex >= 0 && existingIndex < observedEntryIds.lastIndex

        if (existingIndex >= 0) {
            while (observedEntryIds.size > existingIndex + 1) {
                observedEntryIds.removeAt(observedEntryIds.lastIndex)
            }
        } else {
            if (prevId != null) {
                val prevIndex = observedEntryIds.indexOf(prevId)
                if (prevIndex >= 0) {
                    while (observedEntryIds.size > prevIndex + 1) {
                        observedEntryIds.removeAt(observedEntryIds.lastIndex)
                    }
                } else if (observedEntryIds.isEmpty()) {
                    observedEntryIds.add(prevId)
                }
            }
            observedEntryIds.add(currentId)
        }

        val prevSafe = previousEntry?.let { entry ->
            val prevTemplate = entry.destination.route ?: return@let null
            resolveSafeRoute(
                current = NavDestinationSnapshot(prevTemplate, entry.arguments.toArgMap()),
                previousSafeRoute = null,
                resolveSeriesIdForEpisode = ::resolveSeriesIdForEpisode
            )
        }

        val safeRoute = resolveSafeRoute(
            current = NavDestinationSnapshot(template, currentEntry.arguments.toArgMap()),
            previousSafeRoute = prevSafe ?: lastCommittedRoute,
            resolveSeriesIdForEpisode = ::resolveSeriesIdForEpisode
        ) ?: return

        recordRouteInternal(safeRoute = safeRoute, isBackPop = isBackPop)
    }

    /**
     * Records an in-screen brand switch (e.g. opening a specific brand card from inside the
     * `brand_catalog/explore_all` directory) where the NavController route itself does not change.
     */
    fun recordInScreenRoute(route: String, isBack: Boolean = false) {
        val sanitized = if (route == "home") "home" else sanitizeForRestore(route, isTv = false) ?: return
        recordRouteInternal(safeRoute = sanitized, isBackPop = isBack)
    }

    private fun recordRouteInternal(safeRoute: String, isBackPop: Boolean) {
        val committed = lastCommittedRoute ?: prefs.getString(KEY_LAST_ROUTE, null)

        if (shouldDeferBackCommit(committed, safeRoute, isBackPop)) {
            pendingBackCommitJob?.cancel()
            pendingBackCommitJob = scope.launch {
                delay(BACK_COMMIT_DELAY_MS)
                persistRoute(safeRoute)
            }
            Log.d(TAG, "Deferred back-pop commit to '$safeRoute' (preserving '$committed' for ${BACK_COMMIT_DELAY_MS}ms)")
        } else {
            pendingBackCommitJob?.cancel()
            pendingBackCommitJob = null
            persistRoute(safeRoute)
        }
    }

    /**
     * Cancels any in-flight back-pop downgrade timer when the Activity pauses, stops, or finishes
     * so rapid Back → Back → Exit keeps the deeper movie/series/brand card persisted.
     */
    fun cancelPendingBackCommit() {
        pendingBackCommitJob?.cancel()
        pendingBackCommitJob = null
    }

    /**
     * Resolves the safe non-streaming route to restore on cold launch, or `null` to stay on `home`.
     * Validates active account ownership and confirms detail entities still exist in ObjectBox.
     */
    fun resolveRestoreRoute(isTv: Boolean): String? {
        val activeAccountId = getActiveAccountId()
        if (activeAccountId <= 0L) return null

        val savedAccountId = prefs.getLong(KEY_ACCOUNT_ID, -1L)
        if (savedAccountId != activeAccountId) return null

        val rawRoute = prefs.getString(KEY_LAST_ROUTE, null)
        val sanitized = sanitizeForRestore(rawRoute, isTv = isTv) ?: return null

        val validated = when {
            sanitized.startsWith("movie_details/") -> {
                val movieId = sanitized.removePrefix("movie_details/").toLongOrNull() ?: 0L
                val exists = movieId > 0L && runCatching {
                    boxStore.boxFor(Movie::class.java).get(movieId) != null
                }.getOrDefault(false)
                if (exists) sanitized else "movies"
            }
            sanitized.startsWith("series_details/") -> {
                val seriesId = sanitized.removePrefix("series_details/").toLongOrNull() ?: 0L
                val exists = seriesId > 0L && runCatching {
                    boxStore.boxFor(Series::class.java).get(seriesId) != null
                }.getOrDefault(false)
                if (exists) sanitized else "series"
            }
            else -> sanitized
        }

        if (requiresAutoPreviewSuppression(validated)) {
            suppressNextAutoPreview.set(true)
        }

        lastCommittedRoute = validated
        Log.i(TAG, "Restoring last destination on launch: $validated (isTv=$isTv)")
        return validated
    }

    fun armSuppressAutoPreview() {
        suppressNextAutoPreview.set(true)
    }

    /**
     * Consumes the one-shot auto-preview suppression flag for cold-restored live screens.
     * Returns `true` once if the screen was restored on app launch (so it should NOT auto-stream),
     * and `false` for normal user navigation.
     */
    fun consumeSuppressAutoPreview(): Boolean {
        return suppressNextAutoPreview.getAndSet(false)
    }

    /**
     * Resolves the safe non-streaming fallback route if Android restored the Activity directly
     * onto a `player/...` backstack entry after process death.
     */
    fun resolveSafeFallbackFromPlayerEntry(
        playerEntry: NavBackStackEntry,
        previousEntry: NavBackStackEntry?,
        isTv: Boolean
    ): String {
        val prevSafe = previousEntry?.let { entry ->
            val prevTemplate = entry.destination.route ?: return@let null
            resolveSafeRoute(
                current = NavDestinationSnapshot(prevTemplate, entry.arguments.toArgMap()),
                previousSafeRoute = null,
                resolveSeriesIdForEpisode = ::resolveSeriesIdForEpisode
            )
        }
        val safe = resolveSafeRoute(
            current = NavDestinationSnapshot(
                routeTemplate = playerEntry.destination.route.orEmpty(),
                args = playerEntry.arguments.toArgMap()
            ),
            previousSafeRoute = prevSafe,
            resolveSeriesIdForEpisode = ::resolveSeriesIdForEpisode
        )
        return sanitizeForRestore(safe, isTv = isTv) ?: "home"
    }

    fun clear() {
        cancelPendingBackCommit()
        observedEntryIds.clear()
        lastCommittedRoute = null
        suppressNextAutoPreview.set(false)
        prefs.edit().clear().apply()
    }
}

/**
 * Lightweight 0ms launch router composable mounted ONLY when a saved non-home route exists.
 * Navigates `[home -> targetRoute]` in the same frame so `HomeScreen` never composes or flashes
 * on launch, while keeping `home` cleanly underneath on the backstack.
 */
@Composable
fun LaunchBootstrapScreen(
    navController: NavHostController,
    lastDestinationStore: LastDestinationStore,
    targetRoute: String?,
    isBootstrappingState: MutableState<Boolean>
) {
    Box(modifier = Modifier.fillMaxSize())
    LaunchedEffect(Unit) {
        lastDestinationStore.resetSessionTracking()
        navController.navigate("home") {
            popUpTo(LastDestinationStore.BOOTSTRAP_ROUTE) { inclusive = true }
            launchSingleTop = true
        }
        val restored = if (!targetRoute.isNullOrBlank()) {
            runCatching {
                navController.navigate(targetRoute) {
                    launchSingleTop = true
                }
                targetRoute
            }.onFailure { e ->
                Log.w("LastDestinationStore", "Failed to restore route '$targetRoute'", e)
            }.getOrNull()
        } else {
            null
        }
        lastDestinationStore.seedInitialStack(
            previousEntry = navController.previousBackStackEntry,
            currentEntry = navController.currentBackStackEntry,
            committedRoute = restored ?: "home"
        )
        isBootstrappingState.value = false
    }
}

/**
 * Tracks navigation transitions on [navController], resets per-Activity tracking on fresh mount,
 * and prevents Android process-death state restoration from ever auto-starting `player/...`.
 */
@Composable
fun RememberLastDestinationEffect(
    navController: NavHostController,
    lastDestinationStore: LastDestinationStore,
    isTv: Boolean,
    isBootstrapping: Boolean
) {
    var hasInitializedNonBootstrap by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(isBootstrapping) {
        if (!isBootstrapping && !hasInitializedNonBootstrap) {
            val currentEntry = navController.currentBackStackEntry
            val currentTemplate = currentEntry?.destination?.route

            if (currentTemplate != null && currentTemplate.startsWith("player/")) {
                val safeRoute = lastDestinationStore.resolveSafeFallbackFromPlayerEntry(
                    playerEntry = currentEntry,
                    previousEntry = navController.previousBackStackEntry,
                    isTv = isTv
                )
                if (LastDestinationStore.requiresAutoPreviewSuppression(safeRoute)) {
                    lastDestinationStore.armSuppressAutoPreview()
                }
                navController.popBackStack()
                if (safeRoute != "home" && navController.currentBackStackEntry?.destination?.route != safeRoute) {
                    runCatching {
                        navController.navigate(safeRoute) {
                            launchSingleTop = true
                        }
                    }
                }
            }

            lastDestinationStore.seedInitialStack(
                previousEntry = navController.previousBackStackEntry,
                currentEntry = navController.currentBackStackEntry
            )
            hasInitializedNonBootstrap = true
        }
    }

    DisposableEffect(navController, isBootstrapping) {
        val listener = NavController.OnDestinationChangedListener { controller, _, _ ->
            if (!isBootstrapping) {
                lastDestinationStore.onDestinationChanged(
                    currentEntry = controller.currentBackStackEntry,
                    previousEntry = controller.previousBackStackEntry
                )
            }
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose {
            navController.removeOnDestinationChangedListener(listener)
        }
    }
}
