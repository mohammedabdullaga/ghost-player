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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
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
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewModelScope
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

sealed class BottomNavScreen(val route: String, val title: String, val icon: ImageVector) {
    object Home : BottomNavScreen("home", "الرئيسية", Icons.Rounded.Home)
    object Live : BottomNavScreen("live", "البث المباشر", Icons.Rounded.LiveTv)
    object Movies : BottomNavScreen("movies", "الأفلام", Icons.Rounded.Movie)
    object Series : BottomNavScreen("series", "المسلسلات", Icons.Rounded.Tv)
    object Favorites : BottomNavScreen("favorites", "المفضلة", Icons.Rounded.Favorite)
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
                            contentDescription = screen.title,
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
                        text = screen.title,
                        color = if (isSelected) Color.White else Color(0x8AFFFFFF),
                        fontSize = 9.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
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

    if (showMoreDialog) {
        ArenaSideMenuDialog(
            account = activeAccount,
            isSyncing = isSyncing,
            onDismiss = { showMoreDialog = false },
            onNavigate = onNavigate,
            onToggleOrientation = onToggleOrientation,
            onSync = {
                Toast.makeText(context, "بدء مزامنة القنوات والمحتوى...", Toast.LENGTH_SHORT).show()
                viewModel.syncCatalog { success, error ->
                    if (success) {
                        Toast.makeText(context, "تم تحديث القنوات والمحتوى بنجاح", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, "فشل التحديث: ${error ?: "خطأ غير معروف"}", Toast.LENGTH_LONG).show()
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
                Triple("home", Icons.Rounded.Home, "الرئيسية"),
                Triple("live", Icons.Rounded.LiveTv, "مباشر"),
                Triple("movies", Icons.Rounded.Movie, "أفلام"),
                Triple("series", Icons.Rounded.Tv, "مسلسلات")
            )

            tabs.forEach { (route, icon, label) ->
                val isSelected = currentRoute == route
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
                            .background(if (isSelected) Color(0x2600E5FF) else Color.Transparent)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (isSelected) Color(0xFF00E5FF) else Color(0xFF8E95A5),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) Color(0xFF00E5FF) else Color(0xFF8E95A5),
                        maxLines = 1
                    )
                }
            }

            // 5th Tab: 3-dots "المزيد" (More) button opening side popup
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
                        contentDescription = "المزيد",
                        tint = if (showMoreDialog) Color(0xFF00E5FF) else Color(0xFF8E95A5),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "المزيد",
                    fontSize = 10.sp,
                    fontWeight = if (showMoreDialog) FontWeight.Bold else FontWeight.Medium,
                    color = if (showMoreDialog) Color(0xFF00E5FF) else Color(0xFF8E95A5),
                    maxLines = 1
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
                            text = "المزيد",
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
                                contentDescription = "إغلاق",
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
                                            text = account?.username?.ifBlank { account.name } ?: "حساب Xtream",
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "معلومات الاشتراك",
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
                                        text = if (isActive) "نشط" else (account?.status ?: "نشط"),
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
                            } ?: "غير محدد"
                            SideInfoRow(label = "تاريخ الانتهاء", value = expiryText)

                            // Connections
                            val connectionsText = "${account?.maxConnections ?: 1} جهاز متزامن"
                            SideInfoRow(label = "عدد الاتصالات", value = connectionsText)
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = "الوصول السريع",
                        color = Color(0xFFA0A5B5),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 2. Action Items
                    SideMenuItem(
                        icon = Icons.Default.Search,
                        iconTint = Color(0xFF00E5FF),
                        title = "البحث",
                        subtitle = "البحث عن القنوات، الأفلام، والمسلسلات",
                        onClick = {
                            onDismiss()
                            onNavigate("search")
                        }
                    )

                    SideMenuItem(
                        icon = Icons.Rounded.Favorite,
                        iconTint = Color(0xFF00E5FF),
                        title = "منطقتي",
                        subtitle = "المفضلة وقائمة متابعة المشاهدة",
                        onClick = {
                            onDismiss()
                            onNavigate("my_area")
                        }
                    )

                    SideMenuItem(
                        icon = Icons.Default.Download,
                        iconTint = Color(0xFF00E5FF),
                        title = "التنزيلات",
                        subtitle = "المحتوى المحفوظ بدون إنترنت",
                        onClick = {
                            onDismiss()
                            onNavigate("downloads")
                        }
                    )

                    SideMenuItem(
                        icon = Icons.Default.Sync,
                        iconTint = Color(0xFF00E5FF),
                        title = if (isSyncing) "جارٍ التحديث..." else "تحديث المحتوى",
                        subtitle = if (isSyncing) "يتم جلب البيانات من السيرفر..." else "مزامنة القنوات والأفلام والمسلسلات مع السيرفر",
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
                        title = "الإعدادات",
                        subtitle = "تخصيص المشغل وتفضيلات العرض",
                        onClick = {
                            onDismiss()
                            onNavigate("settings")
                        }
                    )

                    SideMenuItem(
                        icon = Icons.Default.ScreenRotation,
                        iconTint = Color(0xFF00E5FF),
                        title = "تدوير الشاشة",
                        subtitle = "تبديل بين الوضع العمودي والأفقي",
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
