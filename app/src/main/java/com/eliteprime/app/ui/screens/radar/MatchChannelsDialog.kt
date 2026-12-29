package com.eliteprime.app.ui.screens.radar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.ui.components.MeemAppLogoPlaceholder
import com.eliteprime.app.data.model.MatchDayRelation
import com.eliteprime.app.data.model.MatchGoalEvent
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.data.model.RadarMatchStatus
import com.eliteprime.app.data.radar.SportsChannelMatcher

@Composable
fun MatchChannelsDialog(
    match: RadarMatch,
    isLoading: Boolean,
    channels: List<MatchedRadarChannel>,
    isLoadingGoals: Boolean = false,
    goals: List<MatchGoalEvent> = emptyList(),
    onChannelClick: (MatchedRadarChannel) -> Unit,
    onSearchTeam: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val isFinished = match.status == RadarMatchStatus.FINISHED
    val dayPrefix = when (match.matchDayRelation()) {
        MatchDayRelation.TODAY -> stringResource(R.string.radar_day_today)
        MatchDayRelation.TOMORROW -> stringResource(R.string.radar_day_tomorrow)
        MatchDayRelation.OTHER -> match.formatShortDate()
    }
    val kickoffTime = match.formatLocalKickoffTime()
    val scheduleText = if (dayPrefix.isNotBlank()) "$dayPrefix • $kickoffTime" else kickoffTime

    // Tracks which multi-variant channel dropdown is currently expanded (reset when match changes)
    var expandedChannelId by remember(match.idEvent) { mutableStateOf<Long?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .heightIn(max = 640.dp),
            shape = brandStyle.heroShape,
            color = if (isFinished) com.eliteprime.app.ui.theme.AppColors.Surface else com.eliteprime.app.ui.theme.AppColors.CanvasElevated,
            border = BorderStroke(
                brandStyle.borderWidthDp,
                if (isFinished) com.eliteprime.app.ui.theme.AppColors.Outline else com.eliteprime.app.ui.theme.AppColors.Brand.copy(alpha = 0.32f)
            ),
            tonalElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                if (isFinished) {
                    FinishedMatchGoalsContent(
                        match = match,
                        scheduleText = scheduleText,
                        isLoadingGoals = isLoadingGoals,
                        goals = goals,
                        onDismiss = onDismiss
                    )
                } else {
                    // Compact Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${match.homeTeam} vs ${match.awayTeam}",
                                color = Color.White,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${match.leagueName} • $scheduleText",
                                color = Color(0xFF9AA3B5),
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.generic_close),
                                tint = Color(0xFFA0A8B8),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = Color(0x18FFFFFF))
                    Spacer(modifier = Modifier.height(8.dp))

                    when {
                        isLoading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(
                                        color = com.eliteprime.app.ui.theme.AppColors.Brand,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = stringResource(R.string.radar_channels_loading),
                                        color = Color(0xFF9AA3B5),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }

                        channels.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(96.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.radar_channels_empty),
                                    color = Color(0xFF9AA3B5),
                                    fontSize = 13.sp
                                )
                            }
                        }

                        else -> {
                            // StreamFC-style compact channel list with inline expandable dropdown when 2+ feeds exist
                            LazyColumn(
                                modifier = Modifier.weight(1f, fill = false),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(channels, key = { it.stream.id }) { matched ->
                                    val isExpanded = matched.hasMultipleVariants && expandedChannelId == matched.stream.id
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        CompactChannelRow(
                                            matched = matched,
                                            isExpanded = isExpanded,
                                            onClick = {
                                                if (matched.hasMultipleVariants) {
                                                    expandedChannelId = if (isExpanded) null else matched.stream.id
                                                } else {
                                                    onChannelClick(matched)
                                                }
                                            }
                                        )

                                        AnimatedVisibility(
                                            visible = isExpanded,
                                            enter = expandVertically() + fadeIn(),
                                            exit = shrinkVertically() + fadeOut()
                                        ) {
                                            ChannelVariantsDropdown(
                                                variants = matched.variants,
                                                onVariantClick = onChannelClick
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Two compact team quick-search rows styled like the channel rows
                    if (match.homeTeam.isNotBlank() || match.awayTeam.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = Color(0x16FFFFFF))
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (match.homeTeam.isNotBlank()) {
                                CompactTeamSearchRow(
                                    teamName = match.homeTeam,
                                    crestUrl = match.homeBadgeSmallUrl,
                                    onClick = {
                                        onDismiss()
                                        onSearchTeam(match.homeTeam)
                                    }
                                )
                            }
                            if (match.awayTeam.isNotBlank()) {
                                CompactTeamSearchRow(
                                    teamName = match.awayTeam,
                                    crestUrl = match.awayBadgeSmallUrl,
                                    onClick = {
                                        onDismiss()
                                        onSearchTeam(match.awayTeam)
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

@Composable
private fun CompactChannelRow(
    matched: MatchedRadarChannel,
    isExpanded: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val logoUrl = matched.broadcasterLogoUrl.ifBlank { matched.stream.streamIcon.orEmpty() }
    val cleanTitle = matched.displayName.ifBlank { matched.stream.name }
    val countryCode = matched.countryCode.uppercase()
    val flagEmoji = remember(countryCode) { SportsChannelMatcher.countryCodeToFlag(countryCode) }
    val qualityLabel = matched.qualityLabel

    val borderColor = when {
        isFocused -> Color(0xFF00D2C4)
        isExpanded -> Color(0x8800D2C4)
        else -> Color(0x1FFFFFFF)
    }
    val containerColor = when {
        isFocused -> Color(0xFF1E293B)
        isExpanded -> Color(0xFF1A2232)
        else -> Color(0xFF161C28)
    }

    Surface(
        shape = RoundedCornerShape(11.dp),
        color = containerColor,
        border = BorderStroke(if (isFocused || isExpanded) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Left: Small 32x32 rounded square broadcaster / channel logo
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFF1F283A)),
                contentAlignment = Alignment.Center
            ) {
                if (logoUrl.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = logoUrl,
                        contentDescription = cleanTitle,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp),
                        error = { MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.78f) }
                    )
                } else {
                    MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.78f)
                }
            }

            // Middle: Clean single-line channel name
            Text(
                text = cleanTitle,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            // Right: Quality badge + country flag/AR + dropdown count chevron (when 2+ feeds exist)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (qualityLabel.isNotBlank() && matched.qualityRank >= 3) {
                    QualityBadge(label = qualityLabel, rank = matched.qualityRank)
                }

                when {
                    flagEmoji.isNotBlank() -> {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0x18FFFFFF)
                        ) {
                            Text(
                                text = flagEmoji,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    matched.isArabicChannel || countryCode == "AR" -> {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0x2200E676)
                        ) {
                            Text(
                                text = "AR",
                                color = Color(0xFF00E676),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    countryCode.isNotBlank() -> {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0x18FFFFFF)
                        ) {
                            Text(
                                text = countryCode,
                                color = Color(0xFFC5CEE0),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (matched.hasMultipleVariants) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isExpanded) Color(0x3300D2C4) else Color(0x2200D2C4)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 6.dp, end = 3.dp, top = 2.dp, bottom = 2.dp)
                        ) {
                            Text(
                                text = "${matched.variants.size}",
                                color = Color(0xFF00E5FF),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.radar_channel_choose_quality),
                                tint = Color(0xFF00E5FF),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelVariantsDropdown(
    variants: List<MatchedRadarChannel>,
    onVariantClick: (MatchedRadarChannel) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF0E131C),
        border = BorderStroke(1.dp, Color(0x3300D2C4)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 4.dp, top = 5.dp, bottom = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.radar_channel_choose_quality),
                color = Color(0xFFA59BBA),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
            variants.forEach { variant ->
                ChannelVariantRow(
                    variant = variant,
                    onClick = { onVariantClick(variant) }
                )
            }
        }
    }
}

@Composable
private fun ChannelVariantRow(
    variant: MatchedRadarChannel,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val badgeLabel = variant.qualityLabel.ifBlank { stringResource(R.string.radar_channel_quality_live) }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isFocused) Color(0xFF1E293B) else Color(0xFF151C28),
        border = BorderStroke(
            width = if (isFocused) 1.5.dp else 1.dp,
            color = if (isFocused) Color(0xFF00D2C4) else Color(0x1EFFFFFF)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QualityBadge(label = badgeLabel, rank = variant.qualityRank)

            Text(
                text = variant.stream.name,
                color = Color(0xFFE6ECF7),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = if (isFocused) Color(0xFF00E5FF) else Color(0xFF8A96AA),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun QualityBadge(
    label: String,
    rank: Int
) {
    val (bgColor, textColor) = when {
        rank >= 5 -> Color(0x2800E5FF) to Color(0xFF00E5FF)   // 4K / UHD / 4K RAW
        rank == 4 -> Color(0x2600D2C4) to Color(0xFF00D2C4)   // RAW
        rank == 3 -> Color(0x2400E676) to Color(0xFF00E676)   // FHD / HEVC
        rank == 2 -> Color(0x2290A4AE) to Color(0xFFB0BEC5)   // HD / LIVE
        else -> Color(0x1E788296) to Color(0xFF8C97AB)        // SD / LQ
    }

    Surface(
        shape = RoundedCornerShape(5.dp),
        color = bgColor
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun CompactTeamSearchRow(
    teamName: String,
    crestUrl: String,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(11.dp),
        color = if (isFocused) Color(0xFF1E293B) else Color(0xFF161C28),
        border = BorderStroke(
            width = if (isFocused) 1.75.dp else 1.dp,
            color = if (isFocused) Color(0xFF00D2C4) else Color(0x2E00D2C4)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFF1E2738)),
                contentAlignment = Alignment.Center
            ) {
                if (crestUrl.isNotBlank()) {
                    AsyncImage(
                        model = crestUrl,
                        contentDescription = teamName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.SportsSoccer,
                        contentDescription = null,
                        tint = Color(0xFF8E97A9),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = teamName,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = stringResource(R.string.radar_search_team, teamName),
                tint = Color(0xFF00E5FF),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ColumnScope.FinishedMatchGoalsContent(
    match: RadarMatch,
    scheduleText: String,
    isLoadingGoals: Boolean,
    goals: List<MatchGoalEvent>,
    onDismiss: () -> Unit
) {
    // Top bar with league + schedule + close
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${match.leagueName} • $scheduleText",
            color = Color(0xFF9AA3B5),
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.generic_close),
                tint = Color(0xFFA0A8B8),
                modifier = Modifier.size(20.dp)
            )
        }
    }

    Spacer(modifier = Modifier.height(6.dp))

    // Compact Final Scoreboard Banner
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF151C2A),
        border = BorderStroke(1.dp, Color(0x20FFFFFF)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            FinishedTeamBadgeColumn(
                teamName = match.homeTeam,
                crestUrl = match.homeBadgeSmallUrl,
                modifier = Modifier.weight(1f)
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                Text(
                    text = "${match.homeScore.ifBlank { "0" }} - ${match.awayScore.ifBlank { "0" }}",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0x2600E5FF)
                ) {
                    Text(
                        text = match.rawStatus.ifBlank { stringResource(R.string.radar_status_ft) },
                        color = Color(0xFF00E5FF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            FinishedTeamBadgeColumn(
                teamName = match.awayTeam,
                crestUrl = match.awayBadgeSmallUrl,
                modifier = Modifier.weight(1f)
            )
        }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // Section title
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Default.SportsSoccer,
            contentDescription = null,
            tint = Color(0xFF00E5FF),
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = stringResource(R.string.radar_goals_section_title),
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        if (!isLoadingGoals && goals.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0x1E00E5FF)
            ) {
                Text(
                    text = "${goals.size}",
                    color = Color(0xFF00E5FF),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    when {
        isLoadingGoals -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        color = Color(0xFF00E5FF),
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.radar_goals_loading),
                        color = Color(0xFF9AA3B5),
                        fontSize = 12.sp
                    )
                }
            }
        }

        goals.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.radar_goals_empty),
                    color = Color(0xFF9AA3B5),
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        else -> {
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(
                    goals,
                    key = { idx, g -> "${g.minute}_${g.playerName}_$idx" }
                ) { _, goal ->
                    CompactGoalEventRow(
                        goal = goal,
                        teamName = if (goal.isHome) match.homeTeam else match.awayTeam,
                        teamCrestUrl = if (goal.isHome) match.homeBadgeSmallUrl else match.awayBadgeSmallUrl
                    )
                }
            }
        }
    }
}

@Composable
private fun FinishedTeamBadgeColumn(
    teamName: String,
    crestUrl: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color(0xFF1F283A)),
            contentAlignment = Alignment.Center
        ) {
            if (crestUrl.isNotBlank()) {
                AsyncImage(
                    model = crestUrl,
                    contentDescription = teamName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(5.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.SportsSoccer,
                    contentDescription = null,
                    tint = Color(0xFF8E97A9),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = teamName,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CompactGoalEventRow(
    goal: MatchGoalEvent,
    teamName: String,
    teamCrestUrl: String
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isFocused) Color(0xFF1B2436) else Color(0xFF151C2A),
        border = BorderStroke(
            width = if (isFocused) 1.5.dp else 1.dp,
            color = if (isFocused) Color(0xFF00E5FF) else Color(0x18FFFFFF)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Minute pill (e.g., 51')
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = if (goal.isOwnGoal) Color(0x28FF5252) else Color(0x2200E5FF),
                modifier = Modifier.widthIn(min = 38.dp)
            ) {
                Text(
                    text = goal.formattedMinute.ifBlank { "•" },
                    color = if (goal.isOwnGoal) Color(0xFFFF6B6B) else Color(0xFF00E5FF),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }

            // Player cutout avatar (with soccer icon fallback)
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1E2738)),
                contentAlignment = Alignment.Center
            ) {
                if (goal.playerCutoutSmallUrl.isNotBlank()) {
                    AsyncImage(
                        model = goal.playerCutoutSmallUrl,
                        contentDescription = goal.playerName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.SportsSoccer,
                        contentDescription = null,
                        tint = Color(0xFF9AA3B5),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Scorer name + PEN/OG badge + Assist
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = goal.playerName,
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (goal.isPenalty) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0x2600D2C4)
                        ) {
                            Text(
                                text = stringResource(R.string.radar_goal_penalty),
                                color = Color(0xFF00E5FF),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    } else if (goal.isOwnGoal) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0x29FF5252)
                        ) {
                            Text(
                                text = stringResource(R.string.radar_goal_own_goal),
                                color = Color(0xFFFF6B6B),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                if (goal.assistName.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.radar_goal_assist_format, goal.assistName),
                        color = Color(0xFF9AA3B5),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Team crest showing who scored
            if (teamCrestUrl.isNotBlank()) {
                AsyncImage(
                    model = teamCrestUrl,
                    contentDescription = teamName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
