package com.eliteprime.app.ui.screens.settings

import android.content.res.Configuration
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eliteprime.app.BuildConfig
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.XtreamAccount
import com.eliteprime.app.domain.model.ControlPlaneConfig
import com.eliteprime.app.domain.model.DownloadStorageConfig
import com.eliteprime.app.domain.model.HomeShelfId
import com.eliteprime.app.domain.model.HomeShelfItemConfig
import com.eliteprime.app.domain.model.ProxyTestResult
import com.eliteprime.app.domain.model.Socks5ProxyConfig
import com.eliteprime.app.ui.components.AppUpdatesControlCard
import com.eliteprime.app.ui.components.CategoryManagementDialog
import com.eliteprime.app.ui.components.CloudProfileSyncCard
import com.eliteprime.app.ui.components.MeemLogo
import com.eliteprime.app.ui.components.MeemLogoVariant
import com.eliteprime.app.ui.components.Socks5ProxyControlSection
import com.eliteprime.app.ui.components.SupportContactCard
import com.eliteprime.app.util.isTelevisionDevice
import com.eliteprime.app.util.speedtest.InternetSpeedTestSnapshot
import java.text.SimpleDateFormat
import java.util.*

private enum class SettingCategory(
    val labelRes: Int,
    val subtitleRes: Int,
    val icon: ImageVector
) {
    ACCOUNT(
        R.string.settings_cat_account,
        R.string.settings_cat_account_desc,
        Icons.Default.Person
    ),
    HOME_DISPLAY(
        R.string.settings_cat_home_display,
        R.string.settings_cat_home_display_desc,
        Icons.Default.DashboardCustomize
    ),
    CONTENT(
        R.string.settings_cat_content,
        R.string.settings_cat_content_desc,
        Icons.Default.Category
    ),
    PLAYBACK(
        R.string.settings_cat_playback,
        R.string.settings_cat_playback_desc,
        Icons.Default.PlayCircle
    ),
    SUBTITLES(
        R.string.settings_cat_subtitles,
        R.string.settings_cat_subtitles_desc,
        Icons.Default.Subtitles
    ),
    NETWORK(
        R.string.settings_cat_network,
        R.string.settings_cat_network_desc,
        Icons.Default.NetworkCheck
    ),
    ABOUT(
        R.string.settings_cat_about,
        R.string.settings_cat_about_desc,
        Icons.Default.Info
    ),
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onNavigateToOnboarding: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val homeShelves by viewModel.homeShelves.collectAsStateWithLifecycle()
    val isCategoryManagerOpen by viewModel.isCategoryManagerOpen.collectAsStateWithLifecycle()
    val activeCategoryTab by viewModel.activeCategoryTab.collectAsStateWithLifecycle()
    val managedCategories by viewModel.activeManagedCategories.collectAsStateWithLifecycle()
    val selectedManagedIds by viewModel.activeSelectedCategoryIds.collectAsStateWithLifecycle()
    val savedTab by viewModel.selectedSettingTab.collectAsState()
    var selectedCategory by remember {
        val initial = try { SettingCategory.valueOf(savedTab) } catch (_: Exception) { SettingCategory.ACCOUNT }
        mutableStateOf(initial)
    }
    val isTv = LocalContext.current.isTelevisionDevice()

    var showEditDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val configuration = LocalConfiguration.current
    val isPortrait = !isTv && (configuration.orientation == Configuration.ORIENTATION_PORTRAIT)

    if (isPortrait) {
        // ====================================================================
        // MOBILE PORTRAIT — CLEAN EDITORIAL HEADER + HORIZONTAL PILL TABS
        // ====================================================================
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(SettingsPalette.CanvasBg)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Editorial Bar (borderless, crisp typography)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        onClick = onBack,
                        shape = CircleShape,
                        color = SettingsPalette.GroupBg,
                        border = BorderStroke(1.dp, SettingsPalette.Hairline),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.generic_back),
                                tint = SettingsPalette.TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.nav_settings),
                        color = SettingsPalette.TextPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp
                    )
                }

                if (selectedCategory == SettingCategory.ACCOUNT && uiState.isSyncing) {
                    SettingsPillBadge(
                        text = stringResource(R.string.settings_syncing),
                        dotColor = SettingsPalette.Accent
                    )
                } else {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        color = SettingsPalette.TextMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Horizontal Category Pill Bar
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SettingCategory.entries) { category ->
                    val isSelected = selectedCategory == category
                    Surface(
                        onClick = {
                            selectedCategory = category
                            viewModel.recordSettingTab(category.name)
                        },
                        shape = CircleShape,
                        color = if (isSelected) SettingsPalette.Accent else SettingsPalette.GroupBg,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) Color.Transparent else SettingsPalette.Hairline
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = category.icon,
                                contentDescription = null,
                                tint = if (isSelected) SettingsPalette.InkOnAccent else SettingsPalette.TextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(category.labelRes),
                                color = if (isSelected) SettingsPalette.InkOnAccent else SettingsPalette.TextSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(SettingsPalette.HairlineDivider)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                SettingsCategoryContent(
                    selectedCategory = selectedCategory,
                    uiState = uiState,
                    homeShelves = homeShelves,
                    viewModel = viewModel,
                    isTv = false,
                    isCompact = true,
                    onEditAccount = { showEditDialog = true },
                    onLogoutClick = { showLogoutDialog = true },
                    onRerunOnboarding = {
                        viewModel.prepareOnboardingRerun { onNavigateToOnboarding() }
                    }
                )
            }
        }
    } else {
        // ====================================================================
        // MOBILE LANDSCAPE / TABLET — FULL-BLEED SPLIT CANVAS
        // ====================================================================
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(SettingsPalette.CanvasBg)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Left Rail
            Column(
                modifier = Modifier
                    .width(248.dp)
                    .fillMaxHeight()
                    .background(SettingsPalette.RailBg)
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            onClick = onBack,
                            shape = CircleShape,
                            color = SettingsPalette.GroupBg,
                            border = BorderStroke(1.dp, SettingsPalette.Hairline),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.generic_back),
                                    tint = SettingsPalette.TextPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.nav_settings),
                            color = SettingsPalette.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(SettingCategory.entries) { category ->
                            MobileRailItem(
                                label = stringResource(category.labelRes),
                                icon = category.icon,
                                isSelected = selectedCategory == category,
                                onClick = {
                                    selectedCategory = category
                                    viewModel.recordSettingTab(category.name)
                                }
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(SettingsPalette.HairlineDivider)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = com.eliteprime.app.ui.theme.LocalBrandConfig.current.resolvedAppName(),
                            color = SettingsPalette.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            color = SettingsPalette.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(SettingsPalette.Hairline)
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 820.dp)
                ) {
                    SettingsCategoryContent(
                        selectedCategory = selectedCategory,
                        uiState = uiState,
                        homeShelves = homeShelves,
                        viewModel = viewModel,
                        isTv = isTv,
                        isCompact = false,
                        onEditAccount = { showEditDialog = true },
                        onLogoutClick = { showLogoutDialog = true },
                        onRerunOnboarding = {
                            viewModel.prepareOnboardingRerun { onNavigateToOnboarding() }
                        }
                    )
                }
            }
        }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = {
                Text(
                    stringResource(R.string.settings_logout_confirm_title),
                    fontWeight = FontWeight.Bold,
                    color = SettingsPalette.TextPrimary
                )
            },
            text = {
                Text(
                    stringResource(R.string.settings_logout_confirm_msg),
                    color = SettingsPalette.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        viewModel.logout()
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SettingsPalette.Danger),
                    shape = CircleShape
                ) {
                    Text(
                        stringResource(R.string.nav_logout),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(
                        stringResource(android.R.string.cancel),
                        color = SettingsPalette.TextSecondary
                    )
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = SettingsPalette.GroupElevated,
            titleContentColor = SettingsPalette.TextPrimary,
            textContentColor = SettingsPalette.TextSecondary
        )
    }

    if (showEditDialog && uiState.account != null) {
        EditAccountDialog(
            account = uiState.account!!,
            onDismiss = { showEditDialog = false },
            onSave = { updated ->
                viewModel.updateAccount(updated)
                showEditDialog = false
            }
        )
    }

    if (isCategoryManagerOpen) {
        CategoryManagementDialog(
            categories = managedCategories,
            selectedIds = selectedManagedIds,
            onToggleSelect = { viewModel.toggleCategorySelection(it) },
            onSelectAll = { viewModel.selectAllManagedCategories() },
            onClearSelect = { viewModel.clearManagedCategorySelection() },
            onMoveUp = { viewModel.moveManagedCategoriesUp() },
            onMoveDown = { viewModel.moveManagedCategoriesDown() },
            onMoveToTop = { viewModel.moveManagedCategoriesToTop() },
            onMoveToBottom = { viewModel.moveManagedCategoriesToBottom() },
            onToggleHide = { viewModel.toggleHideSelectedManagedCategories() },
            onToggleSingleHide = { viewModel.toggleSingleManagedCategoryHidden(it) },
            onSave = { viewModel.saveManagedCategories() },
            onDismiss = { viewModel.dismissCategoryManager() },
            activeContentTab = activeCategoryTab,
            onSelectContentTab = { viewModel.selectCategoryTab(it) }
        )
    }
}

@Composable
private fun MobileRailItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        color = if (isSelected) SettingsPalette.AccentSoft else Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        border = if (isSelected) BorderStroke(1.dp, SettingsPalette.AccentBorder.copy(alpha = 0.4f)) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) SettingsPalette.Accent else Color.Transparent)
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) SettingsPalette.Accent else SettingsPalette.TextMuted,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = if (isSelected) SettingsPalette.TextPrimary else SettingsPalette.TextSecondary,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 13.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsCategoryContent(
    selectedCategory: SettingCategory,
    uiState: SettingsUiState,
    homeShelves: List<HomeShelfItemConfig>,
    viewModel: SettingsViewModel,
    isTv: Boolean,
    isCompact: Boolean,
    onEditAccount: () -> Unit,
    onLogoutClick: () -> Unit,
    onRerunOnboarding: () -> Unit
) {
    val contentPadding = if (isCompact) {
        PaddingValues(horizontal = 18.dp, vertical = 18.dp)
    } else {
        PaddingValues(horizontal = 32.dp, vertical = 24.dp)
    }

    when (selectedCategory) {
        SettingCategory.ACCOUNT -> {
            val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                item {
                    SettingsPageHeader(
                        title = stringResource(selectedCategory.labelRes),
                        subtitle = stringResource(selectedCategory.subtitleRes),
                        isTv = false
                    )
                }

                item {
                    uiState.account?.let { account ->
                        MobileBentoAccountCard(
                            account = account,
                            liveCount = uiState.liveCount.toInt(),
                            movieCount = uiState.movieCount.toInt(),
                            seriesCount = uiState.seriesCount.toInt(),
                            epgCount = uiState.epgCount.toInt(),
                            isSyncing = uiState.isSyncing,
                            onRefresh = { viewModel.syncAll() },
                            onEdit = onEditAccount
                        )
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingsSectionHeader(title = stringResource(R.string.settings_cross_device_sync))
                        CloudProfileSyncCard(
                            syncState = cloudSyncState,
                            onSyncNow = { viewModel.triggerCloudUserSyncNow() },
                            accentColor = SettingsPalette.Accent,
                            isTv = isTv
                        )
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingsSectionHeader(title = "Session")
                        SettingsGroupCard(
                            borderColor = SettingsPalette.Danger.copy(alpha = 0.22f)
                        ) {
                            SettingsGroupRow(
                                title = stringResource(R.string.nav_logout),
                                subtitle = stringResource(R.string.nav_logout_subtitle),
                                icon = Icons.AutoMirrored.Filled.Logout,
                                isDestructive = true,
                                isTv = false,
                                showChevron = true,
                                onClick = onLogoutClick
                            )
                        }
                    }
                }
            }
        }

        SettingCategory.HOME_DISPLAY -> {
            val brandConfig by viewModel.brandConfig.collectAsStateWithLifecycle()
            val userThemePreset by viewModel.userThemePreset.collectAsStateWithLifecycle()
            val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
            val askProfileOnLaunch by viewModel.askProfileOnLaunch.collectAsStateWithLifecycle()
            val tasteProfile by viewModel.tasteProfileState.collectAsStateWithLifecycle()
            val openProfilePicker = com.eliteprime.app.ui.theme.LocalOpenProfilePicker.current
            HomeDisplaySettingsContent(
                category = selectedCategory,
                contentPadding = contentPadding,
                currentLanguage = uiState.language,
                onLanguageChange = { viewModel.setLanguage(it) },
                allowThemeSwitch = brandConfig.ui.allowUserThemeSwitch,
                activeThemePreset = userThemePreset ?: brandConfig.theme.defaultPreset,
                onThemePresetChange = { viewModel.setUserThemePreset(it) },
                activeProfileName = activeProfile.name,
                askProfileOnLaunch = askProfileOnLaunch,
                onOpenProfilePicker = openProfilePicker,
                onAskProfileOnLaunchChange = { viewModel.setAskProfileOnLaunch(it) },
                tasteSummary = stringResource(
                    R.string.settings_taste_summary,
                    tasteProfile.selectedGenres.size,
                    tasteProfile.selectedBrands.size,
                    tasteProfile.prewarmCount
                ),
                onRerunOnboarding = onRerunOnboarding,
                isTv = isTv,
                homeShelves = homeShelves,
                onToggleShelf = { viewModel.toggleHomeShelf(it) },
                onMoveShelfUp = { viewModel.moveHomeShelfUp(it) },
                onMoveShelfDown = { viewModel.moveHomeShelfDown(it) },
                onResetShelves = { viewModel.resetHomeShelvesToDefault() }
            )
        }

        SettingCategory.CONTENT -> {
            ContentStorageSettingsContent(
                category = selectedCategory,
                contentPadding = contentPadding,
                hideNonArContent = uiState.hideNonArContent,
                onHideNonArContentChange = { viewModel.setHideNonArContent(it) },
                storageConfig = uiState.storageConfig,
                onFolderSelected = { viewModel.updateStorageConfig(it) },
                onManageCategories = { viewModel.openCategoryManager() },
                onClearCache = { viewModel.clearCache() }
            )
        }

        SettingCategory.PLAYBACK -> {
            PlaybackSettingsContent(
                category = selectedCategory,
                contentPadding = contentPadding,
                uiState = uiState,
                viewModel = viewModel
            )
        }

        SettingCategory.SUBTITLES -> {
            SubtitlesSettingsContent(
                category = selectedCategory,
                contentPadding = contentPadding,
                uiState = uiState,
                viewModel = viewModel
            )
        }

        SettingCategory.NETWORK -> {
            val controlConfig by viewModel.controlPlaneConfig.collectAsStateWithLifecycle()
            val proxyConfig by viewModel.proxyConfig.collectAsStateWithLifecycle()
            val proxyAuthWarning by viewModel.proxyAuthWarning.collectAsStateWithLifecycle()
            val isTestingProxy by viewModel.isTestingProxy.collectAsStateWithLifecycle()
            val isRefreshingPanel by viewModel.isRefreshingPanel.collectAsStateWithLifecycle()
            val proxyTestResult by viewModel.proxyTestResult.collectAsStateWithLifecycle()
            NetworkSettingsContent(
                category = selectedCategory,
                contentPadding = contentPadding,
                controlConfig = controlConfig,
                proxyConfig = proxyConfig,
                proxyAuthWarning = proxyAuthWarning,
                isEnabled = uiState.isSecureConnectionEnabled,
                onToggle = { viewModel.setSecureConnectionEnabled(it) },
                isTestingProxy = isTestingProxy,
                isRefreshingPanel = isRefreshingPanel,
                proxyTestResult = proxyTestResult,
                onRunProxyTest = { viewModel.runProxyTest() },
                onRefreshPanel = { viewModel.refreshControlPlaneConfig() },
                isTestingSpeed = uiState.isSpeedTesting,
                speedResult = uiState.speedTestResult,
                speedError = uiState.speedTestError,
                onRunSpeedTest = { viewModel.runSpeedTest() },
                isTv = isTv
            )
        }

        SettingCategory.ABOUT -> {
            val controlConfig by viewModel.controlPlaneConfig.collectAsStateWithLifecycle()
            AboutSettingsContent(
                category = selectedCategory,
                contentPadding = contentPadding,
                uiState = uiState,
                controlConfig = controlConfig,
                onCheckUpdate = { viewModel.checkForUpdates() },
                isTv = isTv
            )
        }
    }
}

// ============================================================================
// BENTO EDITORIAL ACCOUNT CARD
// ============================================================================

@Composable
private fun MobileBentoAccountCard(
    account: XtreamAccount,
    liveCount: Int,
    movieCount: Int,
    seriesCount: Int,
    epgCount: Int,
    isSyncing: Boolean,
    onRefresh: () -> Unit,
    onEdit: () -> Unit
) {
    val brandConfig = com.eliteprime.app.ui.theme.LocalBrandConfig.current
    val displayName = brandConfig.resolvedAccountDisplayName(account.name)
    val initials = remember(displayName, account.username) {
        val source = displayName.ifBlank { account.username }
        source.trim()
            .split(" ", "_", "-")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "M" }
    }
    val unknownLabel = stringResource(R.string.generic_unknown)
    val expirationDate = remember(account.expiryDate, unknownLabel) {
        account.expiryDate?.let {
            SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(it))
        } ?: unknownLabel
    }

    SettingsGroupCard(cornerRadius = 20.dp) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(180.dp)
                    .offset(x = 50.dp, y = (-60).dp)
                    .background(
                        remember {
                            Brush.radialGradient(
                                colors = listOf(SettingsPalette.Accent.copy(alpha = 0.12f), Color.Transparent)
                            )
                        }
                    )
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(
                                    remember {
                                        Brush.linearGradient(
                                            listOf(Color(0xFF0F3B42), Color(0xFF1A2538))
                                        )
                                    }
                                )
                                .border(1.5.dp, SettingsPalette.AccentBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initials,
                                color = SettingsPalette.AccentBright,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = displayName,
                                    color = SettingsPalette.TextPrimary,
                                    fontSize = 17.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                SettingsPillBadge(
                                    text = stringResource(R.string.generic_status_active),
                                    textColor = SettingsPalette.Success,
                                    containerColor = SettingsPalette.SuccessSoft,
                                    dotColor = SettingsPalette.Success
                                )
                            }

                            Text(
                                text = "@${account.username} · ${stringResource(R.string.settings_account_expires, expirationDate)}",
                                color = SettingsPalette.TextMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsActionPill(
                            label = if (isSyncing) stringResource(R.string.settings_syncing) else stringResource(R.string.settings_sync_data),
                            icon = Icons.Default.Sync,
                            isPrimary = true,
                            isTv = false,
                            isLoading = isSyncing,
                            onClick = onRefresh,
                            modifier = Modifier.weight(1.3f)
                        )
                        SettingsActionPill(
                            label = stringResource(R.string.settings_edit_account_btn),
                            icon = Icons.Default.Edit,
                            isPrimary = false,
                            isTv = false,
                            onClick = onEdit,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(SettingsPalette.HairlineDivider)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.015f))
                        .padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MobileStatCell(
                        label = stringResource(R.string.nav_live_tv),
                        count = liveCount,
                        modifier = Modifier.weight(1f)
                    )
                    MobileVerticalHairline()
                    MobileStatCell(
                        label = stringResource(R.string.nav_movies),
                        count = movieCount,
                        modifier = Modifier.weight(1f)
                    )
                    MobileVerticalHairline()
                    MobileStatCell(
                        label = stringResource(R.string.nav_series),
                        count = seriesCount,
                        modifier = Modifier.weight(1f)
                    )
                    if (epgCount > 0) {
                        MobileVerticalHairline()
                        MobileStatCell(
                            label = "EPG",
                            count = epgCount,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileStatCell(
    label: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = String.format(Locale.getDefault(), "%,d", count),
            color = SettingsPalette.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            color = SettingsPalette.TextMuted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MobileVerticalHairline() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(26.dp)
            .background(SettingsPalette.HairlineDivider)
    )
}

// ============================================================================
// HOME & DISPLAY SETTINGS (SEGMENTED LANGUAGE + UNIFIED HOME LAYOUT STUDIO)
// ============================================================================

@Composable
private fun HomeDisplaySettingsContent(
    category: SettingCategory,
    contentPadding: PaddingValues,
    currentLanguage: String,
    onLanguageChange: (String) -> Unit,
    allowThemeSwitch: Boolean,
    activeThemePreset: String,
    onThemePresetChange: (String) -> Unit,
    activeProfileName: String,
    askProfileOnLaunch: Boolean,
    onOpenProfilePicker: () -> Unit,
    onAskProfileOnLaunchChange: (Boolean) -> Unit,
    tasteSummary: String,
    onRerunOnboarding: () -> Unit,
    isTv: Boolean,
    homeShelves: List<HomeShelfItemConfig>,
    onToggleShelf: (HomeShelfId) -> Unit,
    onMoveShelfUp: (HomeShelfId) -> Unit,
    onMoveShelfDown: (HomeShelfId) -> Unit,
    onResetShelves: () -> Unit
) {
    val activeCount = remember(homeShelves) { homeShelves.count { it.enabled } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item(key = "mobile_home_header") {
            SettingsPageHeader(
                title = stringResource(category.labelRes),
                subtitle = stringResource(category.subtitleRes),
                isTv = isTv
            )
        }

        item(key = "mobile_settings_profiles") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_profiles_section),
                    subtitle = stringResource(R.string.settings_profiles_desc, activeProfileName)
                )
                SettingsGroupCard {
                    SettingsGroupRow(
                        title = stringResource(R.string.profiles_switch_title),
                        subtitle = stringResource(R.string.settings_profiles_desc, activeProfileName),
                        icon = Icons.Default.Person,
                        isTv = isTv,
                        showChevron = true,
                        onClick = onOpenProfilePicker
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_profiles_startup_title),
                        subtitle = stringResource(R.string.settings_profiles_startup_desc),
                        icon = Icons.Default.People,
                        isTv = isTv,
                        onClick = { onAskProfileOnLaunchChange(!askProfileOnLaunch) },
                        trailing = {
                            SettingsCapsuleToggle(checked = askProfileOnLaunch)
                        }
                    )
                }
            }
        }

        if (allowThemeSwitch) {
            item(key = "mobile_settings_theme_preset") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsSectionHeader(
                        title = stringResource(R.string.settings_theme_section_title),
                        subtitle = stringResource(R.string.settings_theme_section_subtitle)
                    )
                    ThemePresetCardsPicker(
                        selectedPreset = activeThemePreset,
                        onSelect = onThemePresetChange,
                        isTv = isTv
                    )
                }
            }
        }

        item(key = "settings_taste_onboarding") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_taste_section_title),
                    subtitle = stringResource(R.string.settings_taste_section_subtitle)
                )
                SettingsGroupCard {
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_taste_rerun_title),
                        subtitle = tasteSummary,
                        icon = Icons.Default.AutoAwesome,
                        isTv = isTv,
                        showChevron = true,
                        onClick = onRerunOnboarding
                    )
                }
            }
        }

        item(key = "mobile_settings_language") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = stringResource(R.string.settings_language))
                SettingsGroupCard {
                    Box(modifier = Modifier.padding(12.dp)) {
                        SettingsSegmentedControl(
                            options = listOf("en" to "English", "ar" to "العربية"),
                            selected = currentLanguage,
                            onSelect = onLanguageChange,
                            isTv = false
                        )
                    }
                }
            }
        }

        item(key = "mobile_settings_shelves") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_home_shelves_title),
                    subtitle = stringResource(R.string.settings_home_shelves_desc),
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SettingsPillBadge(
                                text = stringResource(
                                    R.string.settings_home_shelves_active_count,
                                    activeCount,
                                    homeShelves.size
                                )
                            )
                            SettingsActionPill(
                                label = stringResource(R.string.settings_home_shelves_reset),
                                icon = Icons.Default.RestartAlt,
                                isPrimary = false,
                                isTv = false,
                                onClick = onResetShelves
                            )
                        }
                    }
                )

                SettingsGroupCard {
                    homeShelves.forEachIndexed { index, shelf ->
                        val enabledOrderNumber = if (shelf.enabled) {
                            homeShelves.take(index + 1).count { it.enabled }
                        } else {
                            null
                        }
                        MobileHomeShelfStudioRow(
                            shelf = shelf,
                            orderNumber = enabledOrderNumber,
                            canMoveUp = index > 0,
                            canMoveDown = index < homeShelves.lastIndex,
                            canDisable = !(shelf.enabled && activeCount <= 1),
                            onMoveUp = { onMoveShelfUp(shelf.id) },
                            onMoveDown = { onMoveShelfDown(shelf.id) },
                            onToggle = { onToggleShelf(shelf.id) }
                        )
                        if (index < homeShelves.lastIndex) {
                            SettingsRowDivider(startIndent = 54.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileHomeShelfStudioRow(
    shelf: HomeShelfItemConfig,
    orderNumber: Int?,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canDisable: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggle: () -> Unit
) {
    val meta = remember(shelf.id) { shelf.id.uiMetadata() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = orderNumber?.let { String.format(Locale.US, "%02d", it) } ?: "—",
            color = if (orderNumber != null) SettingsPalette.Accent else SettingsPalette.TextMuted.copy(alpha = 0.5f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(20.dp)
        )

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (shelf.enabled) SettingsPalette.AccentSoft else Color.White.copy(alpha = 0.04f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = meta.icon,
                contentDescription = null,
                tint = if (shelf.enabled) SettingsPalette.Accent else SettingsPalette.TextMuted,
                modifier = Modifier.size(17.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(meta.titleRes),
                    color = if (shelf.enabled) SettingsPalette.TextPrimary else SettingsPalette.TextSecondary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (meta.isExtra) {
                    SettingsPillBadge(
                        text = stringResource(R.string.settings_home_shelf_extra_badge),
                        textColor = SettingsPalette.Warning,
                        containerColor = SettingsPalette.WarningSoft
                    )
                }
            }
            val activeAppName = com.eliteprime.app.ui.theme.LocalBrandConfig.current.resolvedAppName()
            Text(
                text = if (shelf.id == HomeShelfId.TRENDING_NOW) {
                    stringResource(meta.descRes, activeAppName)
                } else {
                    stringResource(meta.descRes)
                },
                color = SettingsPalette.TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MobileMicroArrowButton(
                icon = Icons.Default.KeyboardArrowUp,
                contentDescription = stringResource(R.string.settings_move_up),
                enabled = canMoveUp,
                onClick = onMoveUp
            )
            MobileMicroArrowButton(
                icon = Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.settings_move_down),
                enabled = canMoveDown,
                onClick = onMoveDown
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = canDisable || !shelf.enabled, onClick = onToggle)
            ) {
                SettingsCapsuleToggle(
                    checked = shelf.enabled,
                    enabled = canDisable || !shelf.enabled
                )
            }
        }
    }
}

@Composable
private fun MobileMicroArrowButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = SettingsPalette.GroupElevated,
        shape = CircleShape,
        border = BorderStroke(1.dp, if (enabled) SettingsPalette.Hairline else Color.Transparent),
        modifier = Modifier
            .size(30.dp)
            .alpha(if (enabled) 1f else 0.3f)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = SettingsPalette.TextPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

// ============================================================================
// CONTENT & STORAGE SETTINGS
// ============================================================================

@Composable
private fun ContentStorageSettingsContent(
    category: SettingCategory,
    contentPadding: PaddingValues,
    hideNonArContent: Boolean,
    onHideNonArContentChange: (Boolean) -> Unit,
    storageConfig: DownloadStorageConfig,
    onFolderSelected: (Uri) -> Unit,
    onManageCategories: () -> Unit,
    onClearCache: () -> Unit
) {
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(onFolderSelected)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            SettingsPageHeader(
                title = stringResource(category.labelRes),
                subtitle = stringResource(category.subtitleRes),
                isTv = false
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = stringResource(R.string.settings_content_filter))
                SettingsGroupCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsSegmentedControl(
                            options = listOf(
                                true to stringResource(R.string.settings_content_filter_hide_non_ar),
                                false to stringResource(R.string.settings_content_filter_show_all)
                            ),
                            selected = hideNonArContent,
                            onSelect = onHideNonArContentChange,
                            isTv = false
                        )
                        Text(
                            text = stringResource(R.string.settings_hide_non_ar_desc),
                            color = SettingsPalette.TextMuted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = stringResource(R.string.cat_mgmt_content_categories))
                SettingsGroupCard {
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_manage_categories),
                        subtitle = stringResource(R.string.settings_manage_categories_desc),
                        icon = Icons.Default.SwapVert,
                        isTv = false,
                        showChevron = true,
                        onClick = onManageCategories
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = stringResource(R.string.settings_storage_cache_section))
                SettingsGroupCard {
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_download_folder),
                        subtitle = storageConfig.displayName ?: stringResource(R.string.settings_download_folder_desc),
                        icon = Icons.Default.Folder,
                        isTv = false,
                        showChevron = true,
                        onClick = { folderLauncher.launch(null) }
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_clear_cache_title),
                        subtitle = stringResource(R.string.settings_clear_cache_desc),
                        icon = Icons.Default.CleaningServices,
                        isTv = false,
                        showChevron = true,
                        onClick = onClearCache
                    )
                }
            }
        }
    }
}

// ============================================================================
// PLAYBACK SETTINGS (3 GROUPED CARDS WITH CAPSULE TOGGLES)
// ============================================================================

@Composable
private fun PlaybackSettingsContent(
    category: SettingCategory,
    contentPadding: PaddingValues,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val context = LocalContext.current
    var showBufferDialog by remember { mutableStateOf(false) }
    var showDecoderDialog by remember { mutableStateOf(false) }
    var showPlayerEngineDialog by remember { mutableStateOf(false) }
    var showLiveStreamFormatDialog by remember { mutableStateOf(false) }

    val engineLabel = if (uiState.playerEngineMode == "VLC") {
        stringResource(R.string.settings_player_vlc)
    } else {
        stringResource(R.string.settings_player_exo)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            SettingsPageHeader(
                title = stringResource(category.labelRes),
                subtitle = stringResource(category.subtitleRes),
                isTv = false
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = stringResource(R.string.settings_engine_preferences))
                SettingsGroupCard {
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_player_engine),
                        icon = Icons.Default.PlayCircle,
                        valueText = engineLabel,
                        showChevron = true,
                        isTv = false,
                        onClick = { showPlayerEngineDialog = true }
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_decoder_mode),
                        icon = Icons.Default.Hardware,
                        valueText = formatDecoderModeLabel(uiState.decoderMode, context),
                        showChevron = true,
                        isTv = false,
                        onClick = { showDecoderDialog = true }
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_prevent_standby),
                        subtitle = stringResource(R.string.settings_prevent_standby_subtitle),
                        icon = Icons.Default.BrightnessHigh,
                        isTv = false,
                        onClick = { viewModel.setPreventStandby(!uiState.preventStandby) },
                        trailing = {
                            SettingsCapsuleToggle(checked = uiState.preventStandby)
                        }
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = stringResource(R.string.settings_playback_vod_section))
                SettingsGroupCard {
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_auto_play_next_episode),
                        subtitle = stringResource(R.string.settings_auto_play_next_episode_subtitle),
                        icon = Icons.Default.SkipNext,
                        isTv = false,
                        onClick = { viewModel.setAutoPlayNextEpisode(!uiState.autoPlayNextEpisode) },
                        trailing = {
                            SettingsCapsuleToggle(checked = uiState.autoPlayNextEpisode)
                        }
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_auto_skip_intro_next),
                        subtitle = stringResource(R.string.settings_auto_skip_intro_next_subtitle),
                        icon = Icons.Default.FastForward,
                        isTv = false,
                        onClick = { viewModel.setAutoSkipIntroAndNext(!uiState.autoSkipIntroAndNext) },
                        trailing = {
                            SettingsCapsuleToggle(checked = uiState.autoSkipIntroAndNext)
                        }
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = stringResource(R.string.settings_playback_live_section))
                SettingsGroupCard {
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_live_stream_format),
                        icon = Icons.Default.LiveTv,
                        valueText = formatLiveStreamFormatLabel(
                            uiState.liveStreamFormatMode,
                            uiState.panelDefaultLiveStreamFormat,
                            context
                        ),
                        showChevron = true,
                        isTv = false,
                        onClick = { showLiveStreamFormatDialog = true }
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_live_buffer_size),
                        icon = Icons.Default.Dns,
                        valueText = formatLiveBufferLabel(uiState.liveBufferSize, context),
                        showChevron = true,
                        isTv = false,
                        onClick = { showBufferDialog = true }
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_zap_auto_revert),
                        subtitle = stringResource(R.string.settings_zap_auto_revert_subtitle),
                        icon = Icons.AutoMirrored.Filled.Undo,
                        isTv = false,
                        onClick = { viewModel.setZapAutoRevert(!uiState.zapAutoRevert) },
                        trailing = {
                            SettingsCapsuleToggle(checked = uiState.zapAutoRevert)
                        }
                    )
                }
            }
        }
    }

    if (showBufferDialog) {
        val options = listOf(0, 5000, 10000, 20000, 30000)
        SettingsSelectionDialog(
            title = stringResource(R.string.settings_select_buffer_size),
            onDismiss = { showBufferDialog = false }
        ) {
            options.forEach { size ->
                SelectionOptionRow(
                    label = formatLiveBufferLabel(size, context),
                    isSelected = uiState.liveBufferSize == size,
                    onClick = {
                        viewModel.setLiveBufferSize(size)
                        showBufferDialog = false
                    }
                )
            }
        }
    }

    if (showDecoderDialog) {
        val options = listOf("AUTO", "HARDWARE", "SOFTWARE")
        SettingsSelectionDialog(
            title = stringResource(R.string.settings_select_decoder_mode),
            onDismiss = { showDecoderDialog = false }
        ) {
            options.forEach { mode ->
                SelectionOptionRow(
                    label = formatDecoderModeLabel(mode, context),
                    isSelected = uiState.decoderMode == mode,
                    onClick = {
                        viewModel.setDecoderMode(mode)
                        showDecoderDialog = false
                    }
                )
            }
        }
    }

    if (showPlayerEngineDialog) {
        val options = listOf("VLC", "EXO")
        SettingsSelectionDialog(
            title = stringResource(R.string.settings_select_player_engine),
            onDismiss = { showPlayerEngineDialog = false }
        ) {
            options.forEach { mode ->
                SelectionOptionRow(
                    label = if (mode == "VLC") stringResource(R.string.settings_player_vlc) else stringResource(R.string.settings_player_exo),
                    isSelected = uiState.playerEngineMode == mode,
                    onClick = {
                        viewModel.setPlayerEngineMode(mode)
                        showPlayerEngineDialog = false
                    }
                )
            }
        }
    }

    if (showLiveStreamFormatDialog) {
        val options = listOf("AUTO", "HLS", "M3U8", "MPEG_TS")
        SettingsSelectionDialog(
            title = stringResource(R.string.settings_select_live_stream_format),
            onDismiss = { showLiveStreamFormatDialog = false }
        ) {
            options.forEach { mode ->
                SelectionOptionRow(
                    label = formatLiveStreamFormatLabel(mode, uiState.panelDefaultLiveStreamFormat, context),
                    isSelected = uiState.liveStreamFormatMode == mode,
                    onClick = {
                        viewModel.setLiveStreamFormatMode(mode)
                        showLiveStreamFormatDialog = false
                    }
                )
            }
        }
    }
}

// ============================================================================
// CINEMA SUBTITLES STUDIO (LIVE PREVIEW AT TOP + CIRCULAR COLOR SWATCHES)
// ============================================================================

@Composable
private fun SubtitlesSettingsContent(
    category: SettingCategory,
    contentPadding: PaddingValues,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel
) {
    val sizeOptions = subtitleSizeOptions()
    val textColorOptions = subtitleTextColorOptions()
    val bgColorOptions = subtitleBackgroundColorOptions()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            SettingsPageHeader(
                title = stringResource(category.labelRes),
                subtitle = stringResource(category.subtitleRes),
                isTv = false
            )
        }

        // Live 21:9 Cinema Preview Stage
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp),
                color = Color(0xFF04060A),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, SettingsPalette.Hairline)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 16.dp)
                            .background(
                                remember {
                                    Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xFF1D3048),
                                            Color(0xFF0F1826),
                                            Color(0xFF060910)
                                        )
                                    )
                                }
                            )
                    )
                    SettingsPillBadge(
                        text = stringResource(R.string.generic_preview),
                        textColor = SettingsPalette.TextSecondary,
                        containerColor = Color.Black.copy(alpha = 0.55f),
                        borderColor = SettingsPalette.Hairline,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    )
                    Surface(
                        color = Color(uiState.subtitleStyle.backgroundColorArgb),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 24.dp, start = 16.dp, end = 16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_subtitle_preview_text),
                            color = Color(uiState.subtitleStyle.foregroundColorArgb),
                            fontSize = (15 * uiState.subtitleStyle.textScale).sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = stringResource(R.string.settings_subtitles_behavior_section))
                SettingsGroupCard {
                    SettingsGroupRow(
                        title = stringResource(R.string.settings_auto_ar_subtitle),
                        subtitle = stringResource(R.string.settings_auto_ar_subtitle_subtitle),
                        icon = Icons.Default.Subtitles,
                        isTv = false,
                        onClick = { viewModel.setAutoAssignArabicSubtitle(!uiState.autoAssignArabicSubtitle) },
                        trailing = {
                            SettingsCapsuleToggle(checked = uiState.autoAssignArabicSubtitle)
                        }
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = "Typography & Style")
                SettingsGroupCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_subtitle_size),
                            color = SettingsPalette.TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        SettingsSegmentedControl(
                            options = sizeOptions.map { it.scale to stringResource(it.labelResId) },
                            selected = uiState.subtitleStyle.textScale,
                            onSelect = { scale ->
                                viewModel.setSubtitleStyle(uiState.subtitleStyle.copy(textScale = scale))
                            },
                            isTv = false
                        )
                    }

                    SettingsRowDivider(startIndent = 16.dp)

                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_subtitle_text_color),
                            color = SettingsPalette.TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            items(textColorOptions) { option ->
                                SettingsColorSwatch(
                                    swatchColor = Color(option.colorArgb),
                                    label = stringResource(option.labelResId),
                                    selected = uiState.subtitleStyle.foregroundColorArgb == option.colorArgb,
                                    isTv = false,
                                    onClick = {
                                        viewModel.setSubtitleStyle(
                                            uiState.subtitleStyle.copy(foregroundColorArgb = option.colorArgb)
                                        )
                                    }
                                )
                            }
                        }
                    }

                    SettingsRowDivider(startIndent = 16.dp)

                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_subtitle_background),
                            color = SettingsPalette.TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            items(bgColorOptions) { option ->
                                SettingsColorSwatch(
                                    swatchColor = Color(option.colorArgb),
                                    label = stringResource(option.labelResId),
                                    selected = uiState.subtitleStyle.backgroundColorArgb == option.colorArgb,
                                    isTv = false,
                                    onClick = {
                                        viewModel.setSubtitleStyle(
                                            uiState.subtitleStyle.copy(backgroundColorArgb = option.colorArgb)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// NETWORK & SPEED SETTINGS
// ============================================================================

@Composable
private fun NetworkSettingsContent(
    category: SettingCategory,
    contentPadding: PaddingValues,
    controlConfig: ControlPlaneConfig,
    proxyConfig: Socks5ProxyConfig,
    proxyAuthWarning: String?,
    isEnabled: Boolean,
    onToggle: (Boolean) -> Unit,
    isTestingProxy: Boolean,
    isRefreshingPanel: Boolean,
    proxyTestResult: ProxyTestResult?,
    onRunProxyTest: () -> Unit,
    onRefreshPanel: () -> Unit,
    isTestingSpeed: Boolean,
    speedResult: InternetSpeedTestSnapshot?,
    speedError: String?,
    onRunSpeedTest: () -> Unit,
    isTv: Boolean
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            SettingsPageHeader(
                title = stringResource(category.labelRes),
                subtitle = stringResource(category.subtitleRes),
                isTv = false
            )
        }

        item {
            Socks5ProxyControlSection(
                controlConfig = controlConfig,
                proxyConfig = proxyConfig,
                proxyAuthWarning = proxyAuthWarning,
                isUserEnabled = isEnabled,
                onToggleUserEnabled = onToggle,
                isTestingProxy = isTestingProxy,
                isRefreshingPanel = isRefreshingPanel,
                proxyTestResult = proxyTestResult,
                onRunProxyTest = onRunProxyTest,
                onRefreshPanelConfig = onRefreshPanel,
                accentColor = SettingsPalette.Accent,
                isTv = isTv
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_speed_test_title),
                    trailing = speedResult?.let { res ->
                        {
                            SettingsPillBadge(
                                text = res.transport.name,
                                textColor = SettingsPalette.TextSecondary,
                                containerColor = SettingsPalette.GroupElevated
                            )
                        }
                    }
                )

                SettingsGroupCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_speed_test_check),
                                    color = SettingsPalette.TextMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                if (speedResult != null) {
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = "%.1f".format(speedResult.megabitsPerSecond),
                                            color = SettingsPalette.TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 28.sp,
                                            letterSpacing = (-0.5).sp
                                        )
                                        Text(
                                            text = "Mbps",
                                            color = SettingsPalette.Accent,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(bottom = 4.dp)
                                        )
                                    }
                                } else {
                                    Text(
                                        text = if (isTestingSpeed) "Measuring bandwidth…" else "Ready to test",
                                        color = SettingsPalette.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.5.sp
                                    )
                                }
                            }

                            SettingsActionPill(
                                label = if (isTestingSpeed) "Testing…" else stringResource(R.string.settings_speed_test_run),
                                icon = Icons.Default.Speed,
                                isPrimary = true,
                                isTv = false,
                                enabled = !isTestingSpeed,
                                isLoading = isTestingSpeed,
                                onClick = onRunSpeedTest
                            )
                        }

                        if (speedError != null) {
                            Text(text = speedError, color = SettingsPalette.Danger, fontSize = 12.sp)
                        }

                        val tierLevel = when (speedResult?.recommendedMaxVideoHeight ?: 0) {
                            in 1..480 -> 1
                            in 481..720 -> 2
                            in 721..1080 -> 3
                            in 1081..Int.MAX_VALUE -> 4
                            else -> 0
                        }
                        val tiers = listOf("SD", "HD", "FHD", "4K")
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                tiers.forEachIndexed { idx, label ->
                                    val lit = idx < tierLevel
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (lit) SettingsPalette.Accent else SettingsPalette.GroupElevated
                                                )
                                        )
                                        Text(
                                            text = label,
                                            color = if (lit) SettingsPalette.Accent else SettingsPalette.TextMuted,
                                            fontSize = 10.5.sp,
                                            fontWeight = if (lit) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            if (speedResult != null) {
                                val recommendation = when (speedResult.recommendedMaxVideoHeight) {
                                    480 -> stringResource(R.string.settings_speed_test_sd)
                                    720 -> stringResource(R.string.settings_speed_test_hd)
                                    1080 -> stringResource(R.string.settings_speed_test_fhd)
                                    2160 -> stringResource(R.string.settings_speed_test_4k)
                                    else -> stringResource(R.string.settings_speed_test_max)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = SettingsPalette.Success,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = recommendation,
                                        color = SettingsPalette.TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// ABOUT & UPDATES SETTINGS
// ============================================================================

@Composable
private fun AboutSettingsContent(
    category: SettingCategory,
    contentPadding: PaddingValues,
    uiState: SettingsUiState,
    controlConfig: ControlPlaneConfig,
    onCheckUpdate: () -> Unit,
    isTv: Boolean
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            SettingsPageHeader(
                title = stringResource(category.labelRes),
                subtitle = stringResource(category.subtitleRes),
                isTv = false
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = stringResource(R.string.settings_about_app_info))
                val brandConfig = com.eliteprime.app.ui.theme.LocalBrandConfig.current
                SettingsGroupCard {
                    // Brand Identity Header Banner
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        SettingsPalette.Accent.copy(alpha = 0.10f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MeemLogo(
                            height = 34.dp,
                            maxWidth = 168.dp,
                            variant = MeemLogoVariant.WORDMARK,
                            brandConfigOverride = brandConfig
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = SettingsPalette.Accent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, SettingsPalette.Accent.copy(alpha = 0.34f))
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                color = SettingsPalette.Accent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    SettingsRowDivider(startIndent = 16.dp)
                    AboutKeyValueRow(
                        label = stringResource(R.string.settings_about_app_name),
                        value = brandConfig.resolvedAppName()
                    )
                    SettingsRowDivider(startIndent = 16.dp)
                    AboutKeyValueRow(
                        label = stringResource(R.string.settings_about_developed_by),
                        value = brandConfig.resolvedDevTeamName()
                    )
                    SettingsRowDivider(startIndent = 16.dp)
                    AboutKeyValueRow(
                        label = stringResource(R.string.settings_about_build_version),
                        value = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSectionHeader(title = "OTA Updates")
                AppUpdatesControlCard(
                    currentVersionName = BuildConfig.VERSION_NAME,
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    isChecking = uiState.isCheckingForUpdates,
                    updateStatus = uiState.updateStatus,
                    lastCheckTimestamp = uiState.lastUpdateCheckTimestamp,
                    onCheckForUpdates = onCheckUpdate,
                    accentColor = SettingsPalette.Accent,
                    isTv = isTv
                )
            }
        }

        item {
            SupportContactCard(
                config = controlConfig,
                accentColor = SettingsPalette.Accent,
                isTv = isTv
            )
        }
    }
}

@Composable
private fun AboutKeyValueRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = SettingsPalette.TextMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(text = value, color = SettingsPalette.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ============================================================================
// DIALOGS (MATCHING SETTINGS DESIGN SYSTEM)
// ============================================================================

@Composable
private fun SettingsSelectionDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                color = SettingsPalette.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = content
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.generic_cancel),
                    color = SettingsPalette.TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        containerColor = SettingsPalette.GroupElevated,
        titleContentColor = SettingsPalette.TextPrimary,
        textContentColor = SettingsPalette.TextPrimary,
        shape = RoundedCornerShape(20.dp)
    )
}

@Composable
private fun SelectionOptionRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        color = if (isSelected) SettingsPalette.AccentSoft else SettingsPalette.GroupBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            if (isSelected) SettingsPalette.AccentBorder else SettingsPalette.Hairline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                color = if (isSelected) SettingsPalette.TextPrimary else SettingsPalette.TextSecondary,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 14.sp
            )
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) SettingsPalette.Accent else Color.Transparent)
                    .border(
                        1.5.dp,
                        if (isSelected) SettingsPalette.Accent else SettingsPalette.TextMuted,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = SettingsPalette.InkOnAccent,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EditAccountDialog(
    account: XtreamAccount,
    onDismiss: () -> Unit,
    onSave: (XtreamAccount) -> Unit
) {
    var username by remember { mutableStateOf(account.username) }
    var password by remember { mutableStateOf(account.password) }
    var passwordVisible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.settings_edit_account),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = SettingsPalette.TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.login_username)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SettingsPalette.TextPrimary,
                        unfocusedTextColor = SettingsPalette.TextPrimary,
                        focusedBorderColor = SettingsPalette.Accent,
                        unfocusedBorderColor = SettingsPalette.Hairline,
                        focusedContainerColor = SettingsPalette.GroupBg,
                        unfocusedContainerColor = SettingsPalette.GroupBg,
                        cursorColor = SettingsPalette.Accent
                    )
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.login_password)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                                tint = SettingsPalette.TextMuted
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SettingsPalette.TextPrimary,
                        unfocusedTextColor = SettingsPalette.TextPrimary,
                        focusedBorderColor = SettingsPalette.Accent,
                        unfocusedBorderColor = SettingsPalette.Hairline,
                        focusedContainerColor = SettingsPalette.GroupBg,
                        unfocusedContainerColor = SettingsPalette.GroupBg,
                        cursorColor = SettingsPalette.Accent
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(account.copy(username = username, password = password)) },
                colors = ButtonDefaults.buttonColors(containerColor = SettingsPalette.Accent),
                shape = CircleShape
            ) {
                Text(
                    stringResource(R.string.generic_save_changes),
                    color = SettingsPalette.InkOnAccent,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    stringResource(android.R.string.cancel),
                    color = SettingsPalette.TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        shape = RoundedCornerShape(20.dp),
        containerColor = SettingsPalette.GroupElevated,
        titleContentColor = SettingsPalette.TextPrimary,
        textContentColor = SettingsPalette.TextPrimary
    )
}
