package com.eliteprime.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eliteprime.app.domain.model.ControlPlaneConfig
import com.eliteprime.app.ui.screens.settings.SettingsActionPill
import com.eliteprime.app.ui.screens.settings.SettingsPalette
import kotlinx.coroutines.delay

/**
 * Full-width top scrolling news-ticker bar driven by `meem_control/public_config.announcementBanner`.
 * Docked cleanly above the Login screen and all in-app screens (hidden during fullscreen playback).
 * Non-focusable on Android TV so it never steals D-pad focus.
 */
@Composable
fun ControlPlaneAnnouncementBanner(
    message: String,
    accentColor: Color,
    surfaceColor: Color,
    isTv: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cleanMessage = message.trim()
    if (cleanMessage.isEmpty()) return

    // Repeat with bullet separator so even short alerts scroll continuously across wide TV screens
    val tickerText = remember(cleanMessage) {
        "$cleanMessage     •     $cleanMessage     •     $cleanMessage"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        surfaceColor.copy(alpha = 0.98f),
                        Color(0xFF0E2342).copy(alpha = 0.98f),
                        surfaceColor.copy(alpha = 0.98f)
                    )
                )
            )
            .then(if (!isTv) Modifier.statusBarsPadding() else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTv) 20.dp else 12.dp, vertical = if (isTv) 9.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accentColor.copy(alpha = 0.18f))
                    .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Campaign,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "NOTICE",
                    color = accentColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp
                )
            }

            Text(
                text = tickerText,
                color = Color.White,
                fontSize = if (isTv) 14.sp else 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .weight(1f)
                    .basicMarquee(
                        iterations = Int.MAX_VALUE,
                        repeatDelayMillis = 0,
                        initialDelayMillis = 250,
                        spacing = MarqueeSpacing(64.dp),
                        velocity = if (isTv) 52.dp else 44.dp
                    )
            )

            if (!isTv) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onDismiss)
                        .padding(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss notice",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(accentColor.copy(alpha = 0.55f))
        )
    }
}

/**
 * Full-screen maintenance mode overlay driven by `meem_control/public_config.maintenanceMode`.
 * Traps Back navigation and supports both Mobile touch and Android TV D-pad focus on the Retry button.
 */
@Composable
fun ControlPlaneMaintenanceOverlay(
    config: ControlPlaneConfig,
    isRetrying: Boolean,
    isTv: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Trap hardware Back button while maintenance mode is active
    BackHandler(enabled = true) { /* Maintenance lockout cannot be dismissed with Back */ }

    val accent = remember(config.primaryAccentHex) {
        Color(config.primaryAccentColorArgb() ?: 0xFF00D2C4L)
    }
    val retryFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isTv) {
        if (isTv) {
            delay(180)
            runCatching { retryFocusRequester.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(SettingsPalette.CanvasBg, SettingsPalette.RailBg)
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .border(1.dp, SettingsPalette.Hairline, RoundedCornerShape(22.dp)),
            shape = RoundedCornerShape(22.dp),
            color = SettingsPalette.GroupBg
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 30.dp, vertical = 34.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MeemLogo(
                    height = 44.dp,
                    maxWidth = 210.dp,
                    useImage = true
                )
                Spacer(modifier = Modifier.height(22.dp))
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.dp, accent.copy(alpha = 0.32f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Build,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "${config.resolvedDisplayName()} Maintenance",
                    color = SettingsPalette.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = config.maintenanceMessage.ifBlank {
                        "We are performing scheduled maintenance to improve your experience. Please check back shortly."
                    },
                    color = SettingsPalette.TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )
                val whatsappNumber = config.resolvedWhatsappNumber()
                if (whatsappNumber.isNotBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "WhatsApp Support: $whatsappNumber",
                        color = SettingsPalette.Success,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(26.dp))
                SettingsActionPill(
                    label = if (isRetrying) "Checking…" else "Check Again",
                    onClick = onRetry,
                    modifier = Modifier.focusRequester(retryFocusRequester),
                    icon = Icons.Default.Refresh,
                    isPrimary = true,
                    isTv = isTv,
                    enabled = !isRetrying,
                    isLoading = isRetrying
                )
            }
        }
    }
}
