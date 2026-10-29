package com.eliteprime.app.ui.screens.live

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.ui.components.AlphabetIndexBar
import com.eliteprime.app.ui.components.ArenaBottomNavigationBar
import com.eliteprime.app.ui.components.ArenaCleanMobileTopBar
import com.eliteprime.app.ui.components.PlayerRenderView
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import kotlinx.coroutines.launch
import java.net.URLEncoder

data class LiveCategory(
    val id: String,
    val name: String,
    val iconEmoji: String = "",
    val channelCount: Int,
    val channels: List<ChannelItem>
)

data class ChannelItem(
    val id: String,
    val channelNumber: String,
    val name: String,
    val streamUrl: String,
    val quality: String = "4K UHD",
    val logoUrl: String? = null,
    val epgData: String? = null
)

fun extractResolutionBadge(channelName: String): String? {
    val regex = Regex("""\b(4K|UHD|FHD|HD|SD|RAW)\b""", RegexOption.IGNORE_CASE)
    return regex.find(channelName)?.value?.uppercase()
}

@Composable
fun MobilePortraitLiveScreen(
    viewModel: LiveViewModel = hiltViewModel(),
    onNavigate: (String) -> Unit,
    onPlayChannel: (LiveStream) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val previewChannel by viewModel.previewChannel.collectAsState()
    val expandedCategoryIds = remember { mutableStateMapOf<String, Boolean>() }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val activity = context as? Activity
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    var allLiveCategories by remember { mutableStateOf<List<LiveCategory>>(emptyList()) }

    val lazyListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val mapped = viewModel.getLiveCategoriesWithChannels()
        allLiveCategories = mapped
    }

    val activeChannel = previewChannel?.let {
        ChannelItem(it.id.toString(), "1", it.name, "")
    } ?: allLiveCategories.firstOrNull()?.channels?.firstOrNull()

    Scaffold(
        containerColor = Color(0xFF0B0E14),
        topBar = {
            ArenaCleanMobileTopBar(
                onToggleOrientation = {
                    activity?.requestedOrientation = if (isPortrait) {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    }
                },
                onSearchClick = { onNavigate("search") },
                onSettingsClick = { onNavigate("settings") }
            )
        },
        bottomBar = {
            ArenaBottomNavigationBar(
                currentTab = "live",
                onTabSelected = { route ->
                    when (route) {
                        "home" -> onNavigate("home")
                        "live" -> {}
                        "movies" -> onNavigate("movies")
                        "series" -> onNavigate("series")
                        "favorites" -> onNavigate("favorites")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            // A. TOP LIVE PLAYER (16:9 RATIO) - REAL EXOPLAYER
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
            ) {
                PlayerRenderView(
                    playerEngine = viewModel.playerEngine,
                    modifier = Modifier.fillMaxSize()
                )

                // Fullscreen overlay icon (Bottom End)
                IconButton(
                    onClick = {
                        previewChannel?.let { ch ->
                            onPlayChannel(ch)
                        } ?: run {
                            activeChannel?.let { ch ->
                                val streamId = ch.id.toLongOrNull() ?: 0L
                                val stream = LiveStream(id = streamId, name = ch.name)
                                onPlayChannel(stream)
                            }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    Icon(Icons.Default.Fullscreen, "Fullscreen", tint = Color.White)
                }
            }

            // B. MINI PLAYING INFO & TIMELINE BAR
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF111622))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "الآن: ${activeChannel?.name ?: "اختر قناة للبث"}",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = activeChannel?.epgData ?: "البرنامج التالي: لا توجد بيانات EPG متوفرة",
                    color = Color(0xFF00E5FF),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // C. CATEGORY HEADER & "COLLAPSE ALL" ACTION
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        expandedCategoryIds.clear()
                        coroutineScope.launch {
                            lazyListState.animateScrollToItem(0)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.UnfoldLess, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Text("طي الكل (Collapse All)", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    text = "الباقات والقنوات (CATEGORIES)",
                    color = Color(0xFFA0A5B5),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // D. EXPANDABLE ACCORDION LIST + SIDE ALPHABET INDEX BAR
            Row(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp, end = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allLiveCategories.forEach { category ->
                        val isExpanded = expandedCategoryIds[category.id] == true
                        val isSelected = selectedCategoryId == category.id

                        item(key = "cat_${category.id}") {
                            CategoryAccordionHeader(
                                category = category,
                                isExpanded = isExpanded,
                                isSelected = isSelected,
                                onToggle = {
                                    selectedCategoryId = category.id
                                    expandedCategoryIds[category.id] = !isExpanded
                                }
                            )
                        }

                        if (isExpanded) {
                            items(category.channels, key = { "ch_${it.id}" }) { channel ->
                                ChannelAccordionRow(
                                    channel = channel,
                                    isPlaying = channel.id == activeChannel?.id,
                                    onClick = {
                                        viewModel.getLiveStream(channel.id.toLongOrNull() ?: 0L)?.let { stream ->
                                            viewModel.previewChannel(stream)
                                            viewModel.confirmChannel(stream)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                AlphabetIndexBar(
                    onLetterSelected = { letter ->
                        // Quick scroll
                    }
                )
            }
        }
    }
}

@Composable
fun CategoryAccordionHeader(
    category: LiveCategory,
    isExpanded: Boolean,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) Color(0x1F00E5FF) else (if (isExpanded) Color(0xFF16222F) else Color(0xFF141923)),
        border = BorderStroke(
            width = if (isSelected || isExpanded) 1.5.dp else 1.dp,
            color = if (isSelected || isExpanded) Color(0xFF00E5FF) else Color(0x1AFFFFFF)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowLeft,
                    contentDescription = null,
                    tint = if (isSelected || isExpanded) Color(0xFF00E5FF) else Color(0x8AFFFFFF),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "${category.channelCount} قناة",
                    color = Color(0xFFA0A5B5),
                    fontSize = 11.sp
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = category.name,
                    color = if (isSelected) Color(0xFF00E5FF) else Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
                if (category.iconEmoji.isNotEmpty()) {
                    Text(category.iconEmoji, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
fun ChannelAccordionRow(
    channel: ChannelItem,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val resolutionBadge = remember(channel.name) { extractResolutionBadge(channel.name) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (isPlaying) Color(0x2B00E5FF) else Color(0xFF0F131C),
        border = BorderStroke(
            width = 1.dp,
            color = if (isPlaying) Color(0xFF00E5FF) else Color(0x0FFFFFFF)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 2.dp, bottom = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isPlaying) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Playing",
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Spacer(modifier = Modifier.width(18.dp))
            }

            Text(
                text = cleanStreamName(channel.name),
                color = if (isPlaying) Color(0xFF00E5FF) else Color.White,
                fontSize = 12.5.sp,
                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (resolutionBadge != null) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF202736), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = resolutionBadge,
                            color = if (resolutionBadge == "4K" || resolutionBadge == "UHD") Color(0xFFFFD54F) else Color(0xFF00E5FF),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = channel.channelNumber,
                    color = Color(0xFF8E95A5),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
