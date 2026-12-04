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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.XtreamAccount
import com.eliteprime.app.data.local.entity.XtreamAccount_
import com.eliteprime.app.data.repository.XtreamRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import io.objectbox.kotlin.flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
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
fun ArenaBottomNavigation(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = listOf(
        BottomNavScreen.Home,
        BottomNavScreen.Live,
        BottomNavScreen.CatchUp,
        BottomNavScreen.Movies,
        BottomNavScreen.Series,
        BottomNavScreen.Favorites
    )

    NavigationBar(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(Color(0xDD0B0E14)),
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
                            tint = if (isSelected) Color(0xFF00E5FF) else Color(0x8AFFFFFF),
                            modifier = Modifier.size(20.dp)
                        )
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(3.5.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF00E5FF))
                            )
                        }
                    }
                },
                label = {
                    Text(
                        text = title,
                        color = if (isSelected) Color.White else Color(0x8AFFFFFF),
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
                onComplete(true, null)
            } catch (e: Exception) {
                onComplete(false, e.localizedMessage)
            } finally {
                _isSyncing.value = false
            }
        }
    }
}

@Composable
fun ArenaBottomNavigationBar(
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
        ArenaSideMenuDialog(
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
                        Toast.makeText(context, resources.getString(R.string.sync_failed_reason_toast, error ?: unknownErrorMsg), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
        color = Color(0xF70E121A),
        border = BorderStroke(1.dp, Color(0x1AFFFFFF)),
        tonalElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tabs = listOf(
                Triple("home", Icons.Rounded.Home, stringResource(R.string.nav_home)),
                Triple("live", Icons.Rounded.LiveTv, stringResource(R.string.nav_live_short)),
                Triple("radar", Icons.Default.Radar, stringResource(R.string.nav_radar)),
                Triple("movies", Icons.Rounded.Movie, stringResource(R.string.nav_movies)),
                Triple("series", Icons.Rounded.Tv, stringResource(R.string.nav_series))
            )

            tabs.forEach { (route, icon, label) ->
                val isSelected = currentRoute == route
                val activeTint = if (route == "radar") Color(0xFFA855F7) else Color(0xFF00E5FF)
                val activeBg = if (route == "radar") Color(0x28A855F7) else Color(0x2600E5FF)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onNavigate(route) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) activeBg else Color.Transparent)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (isSelected) activeTint else Color(0xFF8E95A5),
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = label,
                        fontSize = 9.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) activeTint else Color(0xFF8E95A5),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 5th Tab: 3-dots "More" button opening side popup
            val moreLabel = stringResource(R.string.nav_more)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showMoreDialog = true },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (showMoreDialog) Color(0x2600E5FF) else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = moreLabel,
                        tint = if (showMoreDialog) Color(0xFF00E5FF) else Color(0xFF8E95A5),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = moreLabel,
                    fontSize = 10.sp,
                    fontWeight = if (showMoreDialog) FontWeight.Bold else FontWeight.Medium,
                    color = if (showMoreDialog) Color(0xFF00E5FF) else Color(0xFF8E95A5),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ArenaSideMenuDialog(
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
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() },
            contentAlignment = Alignment.CenterEnd
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(310.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* absorb clicks */ },
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                color = Color(0xFF0F141E),
                border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                tonalElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 24.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Header: Title & Close Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.nav_more),
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.generic_close),
                                tint = Color(0xFFA0A5B5),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 1. User Xtream Info Card
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF141C29),
                        border = BorderStroke(1.dp, Color(0x3300E5FF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            // User row & active badge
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
                                            .size(34.dp)
                                            .background(Color(0x2600E5FF), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            tint = Color(0xFF00E5FF),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = account?.username?.ifBlank { account.name } ?: stringResource(R.string.nav_xtream_account),
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(R.string.nav_subscription_info),
                                            color = Color(0xFFA0A5B5),
                                            fontSize = 10.5.sp
                                        )
                                    }
                                }

                                val isActive = account?.status.equals("Active", ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .background(if (isActive) Color(0x2200E676) else Color(0x22FFA726), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = if (isActive) stringResource(R.string.generic_status_active) else (account?.status ?: stringResource(R.string.generic_status_active)),
                                        color = if (isActive) Color(0xFF00E676) else Color(0xFFFFA726),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = Color(0x1AFFFFFF), thickness = 0.8.dp)
                            Spacer(modifier = Modifier.height(10.dp))

                            // Expiration date
                            val expiryText = account?.expiryDate?.let {
                                SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(it))
                            } ?: stringResource(R.string.nav_not_specified)
                            SideInfoRow(label = stringResource(R.string.nav_expiry_date), value = expiryText)

                            // Connections
                            val connectionsText = stringResource(R.string.nav_connections_format, account?.maxConnections ?: 1)
                            SideInfoRow(label = stringResource(R.string.nav_connections), value = connectionsText)
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = stringResource(R.string.nav_quick_access),
                        color = Color(0xFFA0A5B5),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 2. Action Items
                    SideMenuItem(
                        icon = Icons.Default.History,
                        iconTint = Color(0xFFC084FC),
                        title = stringResource(R.string.nav_catch_up),
                        subtitle = stringResource(R.string.nav_catch_up_subtitle),
                        onClick = {
                            onDismiss()
                            onNavigate("catchup")
                        }
                    )

                    SideMenuItem(
                        icon = Icons.Default.Search,
                        iconTint = Color(0xFF00E5FF),
                        title = stringResource(R.string.nav_search),
                        subtitle = stringResource(R.string.nav_search_subtitle),
                        onClick = {
                            onDismiss()
                            onNavigate("search")
                        }
                    )

                    SideMenuItem(
                        icon = Icons.Rounded.Favorite,
                        iconTint = Color(0xFF00E5FF),
                        title = stringResource(R.string.nav_my_area),
                        subtitle = stringResource(R.string.nav_my_area_subtitle),
                        onClick = {
                            onDismiss()
                            onNavigate("my_area")
                        }
                    )

                    SideMenuItem(
                        icon = Icons.Default.Download,
                        iconTint = Color(0xFF00E5FF),
                        title = stringResource(R.string.nav_downloads),
                        subtitle = stringResource(R.string.nav_downloads_subtitle),
                        onClick = {
                            onDismiss()
                            onNavigate("downloads")
                        }
                    )

                    SideMenuItem(
                        icon = Icons.Default.Sync,
                        iconTint = Color(0xFF00E5FF),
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
                        iconTint = Color(0xFF00E5FF),
                        title = stringResource(R.string.nav_settings),
                        subtitle = stringResource(R.string.nav_settings_subtitle),
                        onClick = {
                            onDismiss()
                            onNavigate("settings")
                        }
                    )

                    SideMenuItem(
                        icon = Icons.Default.ScreenRotation,
                        iconTint = Color(0xFF00E5FF),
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
            color = Color(0xFFA0A5B5),
            fontSize = 11.sp
        )
        Text(
            text = value,
            color = Color.White,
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
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF141923),
        border = BorderStroke(1.dp, Color(0x14FFFFFF)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(iconTint.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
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
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = Color(0xFFA0A5B5),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ArenaMobileBottomBar(
    currentTab: String,
    onTabSelected: (String) -> Unit,
    onToggleOrientation: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    ArenaBottomNavigationBar(
        currentRoute = currentTab,
        onNavigate = onTabSelected,
        onToggleOrientation = onToggleOrientation
    )
}
