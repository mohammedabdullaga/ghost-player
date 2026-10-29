package com.eliteprime.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
            .height(54.dp)
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(Color(0xDD0B0E14))
            .windowInsetsPadding(WindowInsets.navigationBars),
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

@Composable
fun ArenaBottomNavigationBar(
    currentTab: String,
    onTabSelected: (String) -> Unit,
    onToggleOrientation: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    ArenaMobileBottomBar(
        currentTab = currentTab,
        onTabSelected = onTabSelected,
        onToggleOrientation = onToggleOrientation,
        onSearchClick = onSearchClick,
        onSettingsClick = onSettingsClick
    )
}

@Composable
fun ArenaMobileBottomBar(
    currentTab: String,
    onTabSelected: (String) -> Unit,
    onToggleOrientation: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    var showMoreMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars),
        color = Color(0xF20B0E14),
        tonalElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tabs = listOf(
                Triple("home", Icons.Rounded.Home, "الرئيسية"),
                Triple("live", Icons.Rounded.LiveTv, "مباشر"),
                Triple("movies", Icons.Rounded.Movie, "أفلام"),
                Triple("series", Icons.Rounded.Tv, "مسلسلات"),
                Triple("favorites", Icons.Rounded.Favorite, "المفضلة")
            )

            tabs.forEach { (route, icon, label) ->
                val isSelected = currentTab == route
                IconButton(
                    onClick = { onTabSelected(route) },
                    modifier = Modifier.size(40.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (isSelected) Color(0xFF00E5FF) else Color(0x66FFFFFF),
                            modifier = Modifier.size(20.dp)
                        )
                        if (isSelected) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .size(3.5.dp)
                                    .background(Color(0xFF00E5FF), CircleShape)
                            )
                        }
                    }
                }
            }

            // Orientation toggle action icon in bottom bar
            IconButton(
                onClick = onToggleOrientation,
                modifier = Modifier
                    .size(36.dp)
                    .background(Color(0x1A00E5FF), RoundedCornerShape(8.dp))
            ) {
                Icon(
                    imageVector = Icons.Default.ScreenRotation,
                    contentDescription = "تبديل العرض",
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(18.dp)
                )
            }

            // 3-Dots More Menu Button
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clickable { showMoreMenu = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "More",
                    tint = Color(0x66FFFFFF),
                    modifier = Modifier.size(20.dp)
                )

                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                    modifier = Modifier.background(Color(0xFF141923))
                ) {
                    DropdownMenuItem(
                        text = { Text("بحث (Search)", color = Color.White) },
                        onClick = {
                            showMoreMenu = false
                            onSearchClick()
                        },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = Color(0xFF00E5FF)) }
                    )
                    DropdownMenuItem(
                        text = { Text("الإعدادات (Settings)", color = Color.White) },
                        onClick = {
                            showMoreMenu = false
                            onSettingsClick()
                        },
                        leadingIcon = { Icon(Icons.Default.Settings, null, tint = Color(0xFF00E5FF)) }
                    )
                }
            }
        }
    }
}
