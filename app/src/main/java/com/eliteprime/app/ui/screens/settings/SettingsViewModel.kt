package com.eliteprime.app.ui.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import com.eliteprime.app.BuildConfig
import com.eliteprime.app.R
import com.eliteprime.app.data.config.CloudflareConfigRepository
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.config.ControlPlaneRepository
import com.eliteprime.app.data.local.entity.*
import com.eliteprime.app.data.personalization.TastePersonalizationRepository
import com.eliteprime.app.data.personalization.TasteProfileState
import com.eliteprime.app.data.repository.CategoryContentType
import com.eliteprime.app.data.repository.CategoryOrderHelper
import com.eliteprime.app.data.update.AppUpdateManager
import com.eliteprime.app.player.PlayerSubtitleStyle
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.repository.UserCloudSyncRepository
import com.eliteprime.app.data.repository.UserCloudSyncState
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.domain.model.BrandConfig
import com.eliteprime.app.domain.model.ControlPlaneConfig
import com.eliteprime.app.domain.model.DownloadStorageConfig
import com.eliteprime.app.domain.model.HomeShelfId
import com.eliteprime.app.domain.model.HomeShelfItemConfig
import com.eliteprime.app.domain.model.ProxyTestResult
import com.eliteprime.app.domain.model.Socks5ProxyConfig
import com.eliteprime.app.domain.repository.DownloadManager
import com.eliteprime.app.ui.screens.live.LiveViewModel
import com.eliteprime.app.util.speedtest.InternetSpeedTestResult
import com.eliteprime.app.util.speedtest.InternetSpeedTestRunner
import com.eliteprime.app.util.speedtest.InternetSpeedTestSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.objectbox.Box
import io.objectbox.BoxStore
import io.objectbox.kotlin.flow
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import javax.inject.Inject

data class SettingsUiState(
    val account: XtreamAccount? = null,
    val liveCount: Long = 0,
    val movieCount: Long = 0,
    val seriesCount: Long = 0,
    val epgCount: Long = 0,
    val isSyncing: Boolean = false,
    val language: String = "en",
    val storageConfig: DownloadStorageConfig = DownloadStorageConfig(),
    val isSecureConnectionEnabled: Boolean = false,
    val isByeDpiAvailable: Boolean = true,
    val isSpeedTesting: Boolean = false,
    val speedTestResult: InternetSpeedTestSnapshot? = null,
    val speedTestError: String? = null,
    val subtitleStyle: PlayerSubtitleStyle = PlayerSubtitleStyle(),
    val autoPlayNextEpisode: Boolean = true,
    val autoSkipIntroAndNext: Boolean = true,
    val autoAssignArabicSubtitle: Boolean = false,
    val zapAutoRevert: Boolean = false,
    val preventStandby: Boolean = true,
    val hideNonArContent: Boolean = true,
    val liveBufferSize: Int = 0,
    val decoderMode: String = "AUTO",
    val playerEngineMode: String = "EXO",
    val liveStreamFormatMode: String = "AUTO",
    val panelDefaultLiveStreamFormat: com.eliteprime.app.domain.model.LiveStreamFormatMode =
        com.eliteprime.app.domain.model.LiveStreamFormatMode.HLS,
    val lastUpdateCheckTimestamp: Long = 0,
    val isCheckingForUpdates: Boolean = false,
    val latestVersion: String? = null,
    val updateStatus: String = "Up to date"
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val boxStore: BoxStore,
    private val xtreamRepository: XtreamRepository,
    private val preferenceRepository: PreferenceRepository,
    private val configRepository: ConfigRepository,
    private val controlPlaneRepository: ControlPlaneRepository,
    private val cloudflareConfigRepository: CloudflareConfigRepository,
    private val userCloudSyncRepository: UserCloudSyncRepository,
    private val tastePersonalizationRepository: TastePersonalizationRepository,
    private val profileRepository: com.eliteprime.app.data.repository.ProfileRepository,
    val appUpdateManager: AppUpdateManager,
    private val downloadManager: DownloadManager,
    private val speedTestRunner: InternetSpeedTestRunner,
    private val okHttpClient: OkHttpClient,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val accountBox = boxStore.boxFor(XtreamAccount::class.java)
    private val categoryBox = boxStore.boxFor(Category::class.java)
    private val customGroupBox = boxStore.boxFor(CustomGroup::class.java)
    private val liveBox = boxStore.boxFor(LiveStream::class.java)
    private val movieBox = boxStore.boxFor(Movie::class.java)
    private val seriesBox = boxStore.boxFor(Series::class.java)
    private val epgBox = boxStore.boxFor(EPGProgram::class.java)

    private val _isSyncing = MutableStateFlow(false)
    private val _isSpeedTesting = MutableStateFlow(false)
    private val _speedTestSnapshot = MutableStateFlow<InternetSpeedTestSnapshot?>(null)
    private val _speedTestError = MutableStateFlow<String?>(null)

    private val _isCheckingForUpdates = MutableStateFlow(false)
    private val _latestVersion = MutableStateFlow<String?>(null)
    private val _updateStatus = MutableStateFlow("Up to date")
    private val _lastUpdateCheckTimestamp = MutableStateFlow(preferenceRepository.getLastUpdateCheckTimestamp())

    // SOCKS5 Proxy & Control Plane live test state
    val controlPlaneConfig: StateFlow<ControlPlaneConfig> = controlPlaneRepository.config
    val brandConfig: StateFlow<BrandConfig> = cloudflareConfigRepository.brandConfig
    val userThemePreset: StateFlow<String?> = preferenceRepository.userThemePreset
    val activeProfile: StateFlow<com.eliteprime.app.domain.model.UserProfile> = profileRepository.activeProfile
    val askProfileOnLaunch: StateFlow<Boolean> = profileRepository.askProfileOnLaunch
    val tasteProfileState: StateFlow<TasteProfileState> = tastePersonalizationRepository.profileState
    val proxyConfig: StateFlow<Socks5ProxyConfig> = controlPlaneRepository.proxyConfig

    fun setAskProfileOnLaunch(enabled: Boolean) {
        profileRepository.setAskProfileOnLaunch(enabled)
    }

    fun prepareOnboardingRerun(onReady: () -> Unit) {
        viewModelScope.launch {
            tastePersonalizationRepository.resetOnboardingForRerun()
            onReady()
        }
    }
    val proxyAuthWarning: StateFlow<String?> = controlPlaneRepository.proxyAuthWarning
    val cloudSyncState: StateFlow<UserCloudSyncState> = userCloudSyncRepository.syncState
    val homeShelves: StateFlow<List<HomeShelfItemConfig>> = preferenceRepository.homeShelves

    fun setUserThemePreset(preset: String?) {
        preferenceRepository.setUserThemePreset(preset)
        profileRepository.syncActiveProfileTheme(preset)
    }

    fun toggleHomeShelf(id: HomeShelfId) {
        preferenceRepository.toggleHomeShelf(id)
    }

    fun moveHomeShelfUp(id: HomeShelfId) {
        preferenceRepository.moveHomeShelfUp(id)
    }

    fun moveHomeShelfDown(id: HomeShelfId) {
        preferenceRepository.moveHomeShelfDown(id)
    }

    fun resetHomeShelvesToDefault() {
        preferenceRepository.resetHomeShelvesToDefault()
    }

    fun triggerCloudUserSyncNow() {
        viewModelScope.launch {
            val ok = userCloudSyncRepository.syncNow()
            if (ok) {
                _userMessage.emit("Favorites & Continue Watching synced")
            } else {
                val err = userCloudSyncRepository.syncState.value.errorMessage
                _userMessage.emit(err ?: "Cloud sync unavailable right now")
            }
        }
    }

    private val _isTestingProxy = MutableStateFlow(false)
    val isTestingProxy: StateFlow<Boolean> = _isTestingProxy.asStateFlow()

    private val _isRefreshingPanel = MutableStateFlow(false)
    val isRefreshingPanel: StateFlow<Boolean> = _isRefreshingPanel.asStateFlow()

    private val _proxyTestResult = MutableStateFlow<ProxyTestResult?>(null)
    val proxyTestResult: StateFlow<ProxyTestResult?> = _proxyTestResult.asStateFlow()

    // Focus position state — survives navigation
    private val _selectedSettingTab = MutableStateFlow<String>("ACCOUNT")
    val selectedSettingTab: StateFlow<String> = _selectedSettingTab.asStateFlow()

    fun recordSettingTab(tabName: String) {
        _selectedSettingTab.value = tabName
    }

    private fun <T> reactiveCount(box: Box<T>): Flow<Long> = callbackFlow {
        val subscription = boxStore.subscribe(box.entityClass)
            .observer { trySend(box.count()) }
        trySend(box.count())
        awaitClose { subscription.cancel() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<SettingsUiState> = combine(
        accountBox.query().equal(XtreamAccount_.isActive, true).build().flow().map { it.firstOrNull() },
        reactiveCount(liveBox),
        reactiveCount(movieBox),
        reactiveCount(seriesBox),
        reactiveCount(epgBox),
        _isSyncing,
        preferenceRepository.language,
        downloadManager.observeStorageState(),
        preferenceRepository.isSecureConnectionEnabled,
        configRepository.isByeDpiAvailable,
        _isSpeedTesting,
        _speedTestSnapshot,
        _speedTestError,
        preferenceRepository.subtitleStyle,
        preferenceRepository.autoPlayNextEpisode,
        preferenceRepository.zapAutoRevert,
        preferenceRepository.preventStandby,
        preferenceRepository.liveBufferSize,
        preferenceRepository.decoderMode,
        preferenceRepository.playerEngineMode,
        _isCheckingForUpdates,
        _latestVersion,
        _updateStatus,
        _lastUpdateCheckTimestamp,
        preferenceRepository.hideNonArContent,
        preferenceRepository.autoSkipIntroAndNext,
        preferenceRepository.autoAssignArabicSubtitle,
        preferenceRepository.liveStreamFormatMode,
        configRepository.defaultLiveStreamFormat
    ) { params ->
        SettingsUiState(
            account = params[0] as? XtreamAccount,
            liveCount = params[1] as Long,
            movieCount = params[2] as Long,
            seriesCount = params[3] as Long,
            epgCount = params[4] as Long,
            isSyncing = params[5] as Boolean,
            language = params[6] as String,
            storageConfig = params[7] as DownloadStorageConfig,
            isSecureConnectionEnabled = params[8] as Boolean,
            isByeDpiAvailable = params[9] as Boolean,
            isSpeedTesting = params[10] as Boolean,
            speedTestResult = params[11] as? InternetSpeedTestSnapshot,
            speedTestError = params[12] as? String,
            subtitleStyle = params[13] as PlayerSubtitleStyle,
            autoPlayNextEpisode = params[14] as Boolean,
            zapAutoRevert = params[15] as Boolean,
            preventStandby = params[16] as Boolean,
            liveBufferSize = params[17] as Int,
            decoderMode = params[18] as String,
            playerEngineMode = params[19] as String,
            isCheckingForUpdates = params[20] as Boolean,
            latestVersion = params[21] as? String,
            updateStatus = params[22] as String,
            lastUpdateCheckTimestamp = params[23] as Long,
            hideNonArContent = params[24] as Boolean,
            autoSkipIntroAndNext = params[25] as Boolean,
            autoAssignArabicSubtitle = params[26] as Boolean,
            liveStreamFormatMode = params[27] as String,
            panelDefaultLiveStreamFormat = params[28] as com.eliteprime.app.domain.model.LiveStreamFormatMode
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    val account = uiState.map { it.account }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setHideNonArContent(hide: Boolean) {
        preferenceRepository.setHideNonArContent(hide)
    }

    fun runProxyTest() {
        if (_isTestingProxy.value) return
        viewModelScope.launch {
            _isTestingProxy.value = true
            _proxyTestResult.value = null
            try {
                _proxyTestResult.value = controlPlaneRepository.runProxyConnectionTest()
            } finally {
                _isTestingProxy.value = false
            }
        }
    }

    fun refreshControlPlaneConfig() {
        if (_isRefreshingPanel.value) return
        viewModelScope.launch {
            _isRefreshingPanel.value = true
            try {
                val updated = controlPlaneRepository.refresh(force = true)
                configRepository.syncControlPlaneUpdate(updated)
                val updatedBrand = cloudflareConfigRepository.refresh(forceRefresh = true)
                configRepository.syncBrandConfigUpdate(updatedBrand)
            } finally {
                _isRefreshingPanel.value = false
            }
        }
    }

    fun runSpeedTest() {
        viewModelScope.launch {
            _isSpeedTesting.value = true
            _speedTestSnapshot.value = null
            _speedTestError.value = null
            
            when (val result = speedTestRunner.run()) {
                is InternetSpeedTestResult.Success -> {
                    _speedTestSnapshot.value = result.snapshot
                }
                is InternetSpeedTestResult.Error -> {
                    _speedTestError.value = result.message
                }
            }
            _isSpeedTesting.value = false
        }
    }

    fun syncAll() {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val updatedBrand = cloudflareConfigRepository.refresh(forceRefresh = true)
                configRepository.syncBrandConfigUpdate(updatedBrand)
                xtreamRepository.syncCategories()
                xtreamRepository.syncAllStreams(
                    onLiveProgress = {},
                    onMovieProgress = {},
                    onSeriesProgress = {}
                )
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun setLanguage(lang: String) {
        preferenceRepository.setLanguage(lang)
    }

    fun setSecureConnectionEnabled(enabled: Boolean) {
        preferenceRepository.setSecureConnectionEnabled(enabled)
    }

    fun setSubtitleStyle(style: PlayerSubtitleStyle) {
        preferenceRepository.setSubtitleStyle(style)
    }

    fun setAutoPlayNextEpisode(enabled: Boolean) {
        preferenceRepository.setAutoPlayNextEpisode(enabled)
    }

    fun setAutoSkipIntroAndNext(enabled: Boolean) {
        preferenceRepository.setAutoSkipIntroAndNext(enabled)
    }

    fun setAutoAssignArabicSubtitle(enabled: Boolean) {
        preferenceRepository.setAutoAssignArabicSubtitle(enabled)
    }

    fun setZapAutoRevert(enabled: Boolean) {
        preferenceRepository.setZapAutoRevert(enabled)
    }

    fun setPreventStandby(enabled: Boolean) {
        preferenceRepository.setPreventStandby(enabled)
    }

    fun setLiveBufferSize(sizeMs: Int) {
        preferenceRepository.setLiveBufferSize(sizeMs)
    }

    fun setDecoderMode(mode: String) {
        preferenceRepository.setDecoderMode(mode)
    }

    fun setPlayerEngineMode(mode: String) {
        preferenceRepository.setPlayerEngineMode(mode)
    }

    fun setLiveStreamFormatMode(mode: String) {
        preferenceRepository.setLiveStreamFormatMode(mode)
    }

    fun checkForUpdates() {
        if (_isCheckingForUpdates.value) return
        viewModelScope.launch {
            _isCheckingForUpdates.value = true
            _updateStatus.value = "Checking Control Panel..."
            try {
                val refreshed = controlPlaneRepository.refresh(force = true)
                val update = configRepository.syncControlPlaneUpdate(
                    controlConfig = refreshed,
                    ignoreSessionDismiss = true
                )
                val now = System.currentTimeMillis()
                preferenceRepository.setLastUpdateCheckTimestamp(now)
                _lastUpdateCheckTimestamp.value = now

                if (update != null) {
                    _latestVersion.value = update.resolvedVersionName
                    _updateStatus.value = "Update available: ${update.resolvedVersionName} (build ${update.resolvedVersionCode})"
                    _userMessage.emit("Update ${update.resolvedVersionName} available")
                } else {
                    _latestVersion.value = BuildConfig.VERSION_NAME
                    val hasNewerWithoutUrl = refreshed.latestVersionCode > BuildConfig.VERSION_CODE &&
                        refreshed.apkDownloadUrl.isBlank()
                    if (hasNewerWithoutUrl) {
                        _updateStatus.value = "Build ${refreshed.latestVersionCode} listed, waiting for APK URL"
                        _userMessage.emit("New version listed in Control Panel, but APK URL is empty")
                    } else {
                        _updateStatus.value = "Up to date (v${BuildConfig.VERSION_NAME} • build ${BuildConfig.VERSION_CODE})"
                        _userMessage.emit("You are on the latest version (v${BuildConfig.VERSION_NAME})")
                    }
                }
            } catch (e: Exception) {
                _updateStatus.value = "Update check failed: ${e.message ?: "Network error"}"
                _userMessage.emit("Failed to check for updates")
            } finally {
                _isCheckingForUpdates.value = false
            }
        }
    }

    fun updateStorageConfig(uri: Uri) {
        viewModelScope.launch {
            downloadManager.updateStorageConfig(uri.toString(), uri.path)
        }
    }

    fun updateAccount(account: XtreamAccount) {
        accountBox.put(account)
    }

    fun logout() {
        xtreamRepository.logout()
    }

    private val _userMessage = MutableSharedFlow<String>()
    val userMessage = _userMessage.asSharedFlow()

    // --- Category Reorder & Hide Control Panel State ---
    private val _isCategoryManagerOpen = MutableStateFlow(false)
    val isCategoryManagerOpen: StateFlow<Boolean> = _isCategoryManagerOpen.asStateFlow()

    private val _activeCategoryTab = MutableStateFlow(CategoryContentType.LIVE)
    val activeCategoryTab: StateFlow<CategoryContentType> = _activeCategoryTab.asStateFlow()

    private val _managedCategoriesByType = MutableStateFlow<Map<CategoryContentType, List<Category>>>(emptyMap())
    private val _selectedCategoryIdsByType = MutableStateFlow<Map<CategoryContentType, Set<Long>>>(emptyMap())

    val activeManagedCategories: StateFlow<List<Category>> = combine(_activeCategoryTab, _managedCategoriesByType) { tab, map ->
        map[tab].orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeSelectedCategoryIds: StateFlow<Set<Long>> = combine(_activeCategoryTab, _selectedCategoryIdsByType) { tab, map ->
        map[tab].orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    fun openCategoryManager(initialTab: CategoryContentType = CategoryContentType.LIVE) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val liveProvider = categoryBox.query()
                    .equal(Category_.type, "live", StringOrder.CASE_INSENSITIVE)
                    .order(Category_.order)
                    .build().use { it.find() }
                val customGroups = customGroupBox.query()
                    .equal(CustomGroup_.groupType, "live", StringOrder.CASE_INSENSITIVE)
                    .order(CustomGroup_.groupOrder)
                    .build().use { it.find() }
                val virtualLive = listOf(
                    Category(id = LiveViewModel.CAT_ID_FAVORITES, categoryName = context.getString(R.string.nav_favorites), isVirtual = true),
                    Category(id = LiveViewModel.CAT_ID_RECENT, categoryName = context.getString(R.string.nav_recent), isVirtual = true)
                )
                val customLive = customGroups.map { cg ->
                    Category(id = cg.id + 1000000, categoryName = cg.name, isVirtual = true, order = cg.groupOrder)
                }
                val liveAll = (virtualLive + customLive + liveProvider).sortedBy { it.order }

                val movieAll = categoryBox.query()
                    .equal(Category_.type, "movie", StringOrder.CASE_INSENSITIVE)
                    .order(Category_.order)
                    .build().use { it.find() }

                val seriesAll = categoryBox.query()
                    .equal(Category_.type, "series", StringOrder.CASE_INSENSITIVE)
                    .order(Category_.order)
                    .build().use { it.find() }

                mapOf(
                    CategoryContentType.LIVE to liveAll,
                    CategoryContentType.MOVIE to movieAll,
                    CategoryContentType.SERIES to seriesAll
                )
            }
            _managedCategoriesByType.value = loaded
            _selectedCategoryIdsByType.value = emptyMap()
            _activeCategoryTab.value = initialTab
            _isCategoryManagerOpen.value = true
        }
    }

    fun selectCategoryTab(tab: CategoryContentType) {
        _activeCategoryTab.value = tab
    }

    fun toggleCategorySelection(categoryId: Long) {
        val tab = _activeCategoryTab.value
        _selectedCategoryIdsByType.update { map ->
            val current = map[tab].orEmpty()
            val next = if (categoryId in current) current - categoryId else current + categoryId
            map + (tab to next)
        }
    }

    fun selectAllManagedCategories() {
        val tab = _activeCategoryTab.value
        val allIds = _managedCategoriesByType.value[tab].orEmpty()
            .filter { !it.isVirtual }
            .map { it.id }
            .toSet()
        _selectedCategoryIdsByType.update { it + (tab to allIds) }
    }

    fun clearManagedCategorySelection() {
        val tab = _activeCategoryTab.value
        _selectedCategoryIdsByType.update { it + (tab to emptySet()) }
    }

    private inline fun updateActiveCategoryList(transform: (List<Category>, Set<Long>) -> List<Category>) {
        val tab = _activeCategoryTab.value
        val selected = _selectedCategoryIdsByType.value[tab].orEmpty()
        _managedCategoriesByType.update { map ->
            val current = map[tab].orEmpty()
            map + (tab to transform(current, selected))
        }
    }

    fun moveManagedCategoriesUp() = updateActiveCategoryList(CategoryOrderHelper::moveSelectedUp)
    fun moveManagedCategoriesDown() = updateActiveCategoryList(CategoryOrderHelper::moveSelectedDown)
    fun moveManagedCategoriesToTop() = updateActiveCategoryList(CategoryOrderHelper::moveSelectedToTop)
    fun moveManagedCategoriesToBottom() = updateActiveCategoryList(CategoryOrderHelper::moveSelectedToBottom)
    fun toggleHideSelectedManagedCategories() = updateActiveCategoryList(CategoryOrderHelper::toggleHideSelected)

    fun toggleSingleManagedCategoryHidden(category: Category) {
        val tab = _activeCategoryTab.value
        _managedCategoriesByType.update { map ->
            val current = map[tab].orEmpty()
            map + (tab to CategoryOrderHelper.toggleSingleHidden(current, category))
        }
    }

    fun saveManagedCategories() {
        val allLists = _managedCategoriesByType.value.values.toList()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                CategoryOrderHelper.saveCategoryLists(boxStore, allLists)
            }
            _isCategoryManagerOpen.value = false
            _managedCategoriesByType.value = emptyMap()
            _selectedCategoryIdsByType.value = emptyMap()
        }
    }

    fun dismissCategoryManager() {
        _isCategoryManagerOpen.value = false
        _managedCategoriesByType.value = emptyMap()
        _selectedCategoryIdsByType.value = emptyMap()
    }

    fun clearCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    // 1. Clear OkHttp Cache
                    okHttpClient.cache?.evictAll()

                    // 2. Clear Coil (ImageLoader) Cache
                    val loader = SingletonImageLoader.get(context)
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()

                    // 3. Clear EPG
                    epgBox.removeAll()

                    _userMessage.emit("Cache cleared successfully")
                } catch (e: Exception) {
                    _userMessage.emit("Failed to clear cache: ${e.message}")
                }
            }
        }
    }
}
