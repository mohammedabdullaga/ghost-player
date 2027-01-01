package com.eliteprime.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.annotation.StringRes
import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.XtreamAccount
import com.eliteprime.app.data.local.entity.XtreamAccount_
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.ui.theme.AppColors
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import io.objectbox.kotlin.flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

sealed class BottomNavScreen(val route: String, @param:StringRes val titleRes: Int, val icon: ImageVector) {
    object Home : BottomNavScreen("home", R.string.nav_home, Icons.Rounded.Home)
    object Live : BottomNavScreen("live", R.string.nav_live_tv, Icons.Rounded.LiveTv)
    object Radar : BottomNavScreen("radar", R.string.nav_radar, Icons.Default.Radar)
    object CatchUp : BottomNavScreen("catchup", R.string.nav_catch_up, Icons.Default.History)
    object Movies : BottomNavScreen("movies", R.string.nav_movies, Icons.Rounded.Movie)
    object Series : BottomNavScreen("series", R.string.nav_series, Icons.Rounded.Tv)
    object Favorites : BottomNavScreen("favorites", R.string.nav_favorites, Icons.Rounded.Favorite)
}

@Composable
fun MeemBottomNavigation(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isKidsMode = com.eliteprime.app.ui.theme.LocalActiveProfile.current.isKids
    val items = buildList {
        add(BottomNavScreen.Home)
        add(BottomNavScreen.Live)
        if (!isKidsMode) add(BottomNavScreen.CatchUp)
        add(BottomNavScreen.Movies)
        add(BottomNavScreen.Series)
        add(BottomNavScreen.Favorites)
    }

    NavigationBar(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(AppColors.CanvasElevated.copy(alpha = 0.96f)),
        containerColor = Color.Transparent,
        tonalElevation = 8.dp
    ) {
        items.forEach { screen ->
            val isSelected = currentRoute == screen.route
            val title = stringResource(screen.titleRes)
            NavigationBarItem(
                selected = isSelected,
                onClick = { onNavigate(screen.route) },
                icon = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = screen.icon,
                            contentDescription = title,
                            tint = if (isSelected) AppColors.Brand else AppColors.TextTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(3.5.dp)
                                    .clip(CircleShape)
                                    .background(AppColors.Brand)
                            )
                        }
                    }
                },
                label = {
                    Text(
                        text = title,
                        color = if (isSelected) AppColors.TextPrimary else AppColors.TextTertiary,
                        fontSize = 9.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = Color.Transparent
                )
            )
        }
    }
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class BottomNavViewModel @Inject constructor(
    boxStore: BoxStore,
    private val xtreamRepository: XtreamRepository
) : ViewModel() {
    val activeAccount = boxStore.boxFor(XtreamAccount::class.java)
        .query()
        .equal(XtreamAccount_.isActive, true)
        .build()
        .flow()
        .map { it.firstOrNull() }
        .flowOn(Dispatchers.IO)

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing = _isSyncing.asStateFlow()

    fun syncCatalog(onComplete: (Boolean, String?) -> Unit) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                xtreamRepository.syncCategories()
                xtreamRepository.syncAllStreams(
                    onLiveProgress = {},
                    onMovieProgress = {},
                    onSeriesProgress = {}
                )
                withContext(Dispatchers.Main) {
                    onComplete(true, null)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onComplete(false, e.localizedMessage)
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }
}

/**
 * Ghost Editorial floating glass pill dock for Mobile Portrait.
 * Pairs visually with [MeemCleanMobileTopBar] using elevated obsidian glass,
 * crisp outline strokes, teal active pills, and safe navigation bar insets.
 */
@Composable
fun MeemBottomNavigationBar(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    onToggleOrientation: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BottomNavViewModel = hiltViewModel()
) {
    val activeAccount by viewModel.activeAccount.collectAsState(initial = null)
    val isSyncing by viewModel.isSyncing.collectAsState()
    var showMoreDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val syncStartedMsg = stringResource(R.string.sync_started_toast)
    val syncSuccessMsg = stringResource(R.string.sync_success_toast)
    val unknownErrorMsg = stringResource(R.string.generic_unknown)
    val resources = context.resources

    if (showMoreDialog) {
        MeemSideMenuDialog(
            account = activeAccount,
            isSyncing = isSyncing,
            onDismiss = { showMoreDialog = false },
            onNavigate = onNavigate,
            onToggleOrientation = onToggleOrientation,
            onSync = {
                Toast.makeText(context, syncStartedMsg, Toast.LENGTH_SHORT).show()
                viewModel.syncCatalog { success, error ->
                    if (success) {
                        Toast.makeText(context, syncSuccessMsg, Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(
                            context,
                            resources.getString(R.string.sync_failed_reason_toast, error ?: unknownErrorMsg),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(AppColors.Canvas)
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp),
            shape = brandStyle.railShape,
            color = AppColors.CanvasElevated.copy(alpha = 0.96f),
            border = BorderStroke(brandStyle.borderWidthDp, AppColors.Outline),
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val controlConfig = com.eliteprime.app.ui.theme.LocalControlPlaneConfig.current
                val isKidsMode = com.eliteprime.app.ui.theme.LocalActiveProfile.current.isKids
                if (isKidsMode) {
                    val kidsTabs = listOf(
                        Triple("home", Icons.Rounded.Home, stringResource(R.string.nav_home)),
                        Triple("live", Icons.Rounded.LiveTv, stringResource(R.string.nav_live_short)),
                        Triple("favorites", Icons.Rounded.Favorite, stringResource(R.string.nav_favorites)),
                        Triple("search", Icons.Default.Search, stringResource(R.string.nav_search))
                    )
                    kidsTabs.forEach { (route, icon, label) ->
                        val isSelected = currentRoute == route
                        MeemDockTabItem(
                            icon = icon,
                            label = label,
                            selected = isSelected,
                            onClick = { onNavigate(route) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    val tabs = buildList {
                        add(Triple("home", Icons.Rounded.Home, stringResource(R.string.nav_home)))
                        add(Triple("live", Icons.Rounded.LiveTv, stringResource(R.string.nav_live_short)))
                        if (controlConfig.sportsRadarEnabled) {
                            add(Triple("radar", Icons.Default.Radar, stringResource(R.string.nav_radar)))
                        }
                        add(Triple("movies", Icons.Rounded.Movie, stringResource(R.string.nav_movies)))
                        add(Triple("series", Icons.Rounded.Tv, stringResource(R.string.nav_series)))
                    }

                    tabs.forEach { (route, icon, label) ->
                        val isSelected = currentRoute == route
                        MeemDockTabItem(
                            icon = icon,
                            label = label,
                            selected = isSelected,
                            onClick = { onNavigate(route) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // 6th Tab: Ghost More drawer trigger
                    MeemDockTabItem(
                        icon = Icons.Default.MoreVert,
                        label = stringResource(R.string.nav_more),
                        selected = showMoreDialog,
                        onClick = { showMoreDialog = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MeemDockTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(brandStyle.navItemShape)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .clip(brandStyle.chipShape)
                .background(if (selected) AppColors.BrandMuted else Color.Transparent)
                .then(
                    if (selected) {
                        Modifier.border(
                            width = brandStyle.borderWidthDp,
                            color = AppColors.Brand.copy(alpha = 0.55f),
                            shape = brandStyle.chipShape
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 10.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) AppColors.Brand else AppColors.TextTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 9.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) AppColors.TextPrimary else AppColors.TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MeemSideMenuDialog(
    account: XtreamAccount?,
    onDismiss: () -> Unit,
    onNavigate: (String) -> Unit,
    onToggleOrientation: () -> Unit,
    isSyncing: Boolean = false,
    onSync: () -> Unit = {}
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.Canvas.copy(alpha = 0.72f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() },
            contentAlignment = Alignment.CenterEnd
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(316.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* absorb clicks */ },
                shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
                color = AppColors.CanvasElevated,
                border = BorderStroke(1.dp, AppColors.Outline),
                shadowElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 18.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Header: Ghost Brand Wordmark & Close Pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            MeemLogo(
                                height = 28.dp,
                                maxWidth = 140.dp
                            )
                            Text(
                                text = stringResource(R.string.nav_more),
                                color = AppColors.TextTertiary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Surface(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(13.dp),
                            color = AppColors.Surface,
                            border = BorderStroke(1.dp, AppColors.Outline),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.generic_close),
                                    tint = AppColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 1. User Xtream Account Card (Ghost Editorial Surface)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = AppColors.Surface,
                        border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f, fill = false)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(AppColors.BrandMuted)
                                            .border(1.dp, AppColors.Brand.copy(alpha = 0.40f), RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            tint = AppColors.Brand,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = account?.username?.ifBlank { account.name }
                                                ?: stringResource(R.string.nav_xtream_account),
                                            color = AppColors.TextPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(R.string.nav_subscription_info),
                                            color = AppColors.TextTertiary,
                                            fontSize = 10.5.sp
                                        )
                                    }
                                }

                                val isActive = account?.status.equals("Active", ignoreCase = true)
                                val statusColor = if (isActive) AppColors.Success else AppColors.Warning
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = statusColor.copy(alpha = 0.16f),
                                    border = BorderStroke(0.8.dp, statusColor.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = if (isActive) stringResource(R.string.generic_status_active)
                                        else (account?.status ?: stringResource(R.string.generic_status_active)),
                                        color = statusColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = AppColors.Divider, thickness = 1.dp)
                            Spacer(modifier = Modifier.height(10.dp))

                            val notSpecifiedLabel = stringResource(R.string.nav_not_specified)
                            val expiryText = remember(account?.expiryDate, notSpecifiedLabel) {
                                account?.expiryDate?.let {
                                    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(it))
                                } ?: notSpecifiedLabel
                            }
                            SideInfoRow(label = stringResource(R.string.nav_expiry_date), value = expiryText)

                            val connectionsText = stringResource(R.string.nav_connections_format, account?.maxConnections ?: 1)
                            SideInfoRow(label = stringResource(R.string.nav_connections), value = connectionsText)
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = stringResource(R.string.nav_quick_access).uppercase(),
                        color = AppColors.TextTertiary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 2. Ghost Editorial Quick Access Items
                    if (!com.eliteprime.app.ui.theme.LocalActiveProfile.current.isKids) {
                        SideMenuItem(
                            icon = Icons.Default.History,
                            iconTint = AppColors.Brand,
                            title = stringResource(R.string.nav_catch_up),
                            subtitle = stringResource(R.string.nav_catch_up_subtitle),
                            onClick = {
                                onDismiss()
                                onNavigate("catchup")
                            }
                        )
                    }

                    SideMenuItem(
                        icon = Icons.Default.Search,
                        iconTint = AppColors.BrandStrong,
                        title = stringResource(R.string.nav_search),
                        subtitle = stringResource(R.string.nav_search_subtitle),
                        onClick = {
                            onDismiss()
                            onNavigate("search")
                        }
                    )

                    SideMenuItem(
                        icon = Icons.Rounded.Favorite,
                        iconTint = AppColors.Live,
                        title = stringResource(R.string.nav_my_area),
                        subtitle = stringResource(R.string.nav_my_area_subtitle),
                        onClick = {
                            onDismiss()
                            onNavigate("my_area")
                        }
                    )

                    if (com.eliteprime.app.ui.theme.LocalControlPlaneConfig.current.downloadsEnabled) {
                        SideMenuItem(
                            icon = Icons.Default.Download,
                            iconTint = AppColors.Info,
                            title = stringResource(R.string.nav_downloads),
                            subtitle = stringResource(R.string.nav_downloads_subtitle),
                            onClick = {
                                onDismiss()
                                onNavigate("downloads")
                            }
                        )
                    }

                    SideMenuItem(
                        icon = Icons.Default.Sync,
                        iconTint = AppColors.Brand,
                        title = stringResource(if (isSyncing) R.string.nav_refreshing else R.string.nav_refresh_content),
                        subtitle = stringResource(if (isSyncing) R.string.nav_refreshing_subtitle else R.string.nav_refresh_subtitle),
                        isLoading = isSyncing,
                        onClick = {
                            if (!isSyncing) {
                                onSync()
                            }
                        }
                    )

                    SideMenuItem(
                        icon = Icons.Default.Settings,
                        iconTint = AppColors.TextSecondary,
                        title = stringResource(R.string.nav_settings),
                        subtitle = stringResource(R.string.nav_settings_subtitle),
                        onClick = {
                            onDismiss()
                            onNavigate("settings")
                        }
                    )

                    SideMenuItem(
                        icon = Icons.Default.ScreenRotation,
                        iconTint = AppColors.Brand,
                        title = stringResource(R.string.nav_rotate_screen),
                        subtitle = stringResource(R.string.nav_rotate_screen_subtitle),
                        onClick = {
                            onDismiss()
                            onToggleOrientation()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SideInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = AppColors.TextTertiary,
            fontSize = 11.sp
        )
        Text(
            text = value,
            color = AppColors.TextPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SideMenuItem(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    isLoading: Boolean = false
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(15.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Outline),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconTint.copy(alpha = 0.14f))
                    .border(0.8.dp, iconTint.copy(alpha = 0.28f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = iconTint
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = AppColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = AppColors.TextTertiary,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = AppColors.TextTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun MeemMobileBottomBar(
    currentTab: String,
    onTabSelected: (String) -> Unit,
    onToggleOrientation: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    MeemBottomNavigationBar(
        currentRoute = currentTab,
        onNavigate = onTabSelected,
        onToggleOrientation = onToggleOrientation
    )
}
