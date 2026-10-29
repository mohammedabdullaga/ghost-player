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

@Composable
fun ArenaBottomNavigationBar(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    onToggleOrientation: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp), // Strictly locked height
        color = Color(0xF20B0E14),
        tonalElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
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
                val isSelected = currentRoute == route
                IconButton(
                    onClick = { onNavigate(route) },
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

            // Orientation toggle action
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
