package com.eliteprime.app.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShieldMoon
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface as TvSurface
import com.eliteprime.app.data.repository.UserCloudSyncState
import com.eliteprime.app.domain.model.ControlPlaneConfig
import com.eliteprime.app.domain.model.ProxyTestResult
import com.eliteprime.app.domain.model.Socks5ProxyConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Reusable SOCKS5 Proxy control & live connection verification card for both Mobile and Android TV.
 * Replaces the legacy ByeDPI toggle and links directly to `meem_control/public_config` +
 * auth-protected `meem_control/proxy_config`.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun Socks5ProxyControlSection(
    controlConfig: ControlPlaneConfig,
    proxyConfig: Socks5ProxyConfig,
    proxyAuthWarning: String?,
    isUserEnabled: Boolean,
    onToggleUserEnabled: (Boolean) -> Unit,
    isTestingProxy: Boolean,
    isRefreshingPanel: Boolean,
    proxyTestResult: ProxyTestResult?,
    onRunProxyTest: () -> Unit,
    onRefreshPanelConfig: () -> Unit,
    accentColor: Color,
    isTv: Boolean,
    modifier: Modifier = Modifier
) {
    val mode = controlConfig.resolvedProxyMode()
    val isConfigured = proxyConfig.isConfigured()
    val isAvailable = controlConfig.proxyEnabled && mode != ControlPlaneConfig.PROXY_MODE_OFF && isConfigured
    val isForced = isAvailable && mode == ControlPlaneConfig.PROXY_MODE_FORCE
    val effectiveChecked = isAvailable && (isForced || isUserEnabled)
    val canUserToggle = isAvailable && !isForced

    val statusText = when {
        !controlConfig.proxyEnabled || mode == ControlPlaneConfig.PROXY_MODE_OFF ->
            "Disabled in Control Panel"
        !isConfigured && !proxyAuthWarning.isNullOrBlank() ->
            "Auth setup required to load SOCKS5 credentials"
        !isConfigured ->
            "Enabled in panel, waiting for SOCKS5 Host & Port"
        isForced ->
            "Forced ON by Admin • ${proxyConfig.maskedEndpoint()}"
        effectiveChecked ->
            "Active • Routing via ${proxyConfig.maskedEndpoint()}"
        else ->
            "Ready (Off) • ${proxyConfig.maskedEndpoint()}"
    }

    val authLabel = if (proxyConfig.username.isNotBlank()) "Auth: User/Pass" else "Auth: None"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "SOCKS5 PROXY ROUTING",
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp
        )

        // Primary SOCKS5 Toggle Card
        if (isTv) {
            var isRowFocused by remember { mutableStateOf(false) }
            TvSurface(
                onClick = { if (canUserToggle) onToggleUserEnabled(!isUserEnabled) },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isRowFocused = it.isFocused }
                    .alpha(if (isAvailable) 1f else 0.72f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.White.copy(alpha = 0.05f),
                    focusedContainerColor = Color.White
                ),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(BorderStroke(2.dp, Color.White))
                )
            ) {
                ProxyToggleRowContent(
                    title = "SOCKS5 Proxy Connection",
                    subtitle = "$statusText • $authLabel",
                    checked = effectiveChecked,
                    canToggle = canUserToggle,
                    accentColor = accentColor,
                    isFocusedWhiteBg = isRowFocused
                )
            }
        } else {
            Surface(
                onClick = { if (canUserToggle) onToggleUserEnabled(!isUserEnabled) },
                color = Color.White.copy(alpha = 0.05f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.dp,
                    if (effectiveChecked) accentColor.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.1f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (isAvailable) 1f else 0.72f)
            ) {
                ProxyToggleRowContent(
                    title = "SOCKS5 Proxy Connection",
                    subtitle = "$statusText • $authLabel",
                    checked = effectiveChecked,
                    canToggle = canUserToggle,
                    accentColor = accentColor,
                    isFocusedWhiteBg = false
                )
            }
        }

        // Auth Warning (e.g., Anonymous Auth not toggled ON yet in meem-tv-control)
        if (!proxyAuthWarning.isNullOrBlank()) {
            Surface(
                color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFFBBF24),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = proxyAuthWarning,
                        color = Color(0xFFFDE68A),
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        // Live SOCKS5 Proxy Connection Test Card
        Surface(
            color = Color.White.copy(alpha = 0.05f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Proxy Connection Verification",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Pulls latest Control Panel config and checks Direct IP vs SOCKS5 IP + Xtream reachability.",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isTv) {
                        var testFocused by remember { mutableStateOf(false) }
                        TvSurface(
                            onClick = { if (!isTestingProxy) onRunProxyTest() },
                            modifier = Modifier.onFocusChanged { testFocused = it.isFocused },
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = accentColor,
                                focusedContainerColor = Color.White
                            ),
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                            border = ClickableSurfaceDefaults.border(
                                focusedBorder = Border(BorderStroke(2.dp, Color.White))
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isTestingProxy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF04131E)
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.NetworkCheck,
                                        contentDescription = null,
                                        tint = Color(0xFF04131E),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = if (isTestingProxy) "Testing…" else "Test SOCKS5 Proxy",
                                    color = Color(0xFF04131E),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                )
                            }
                        }

                        var refreshFocused by remember { mutableStateOf(false) }
                        TvSurface(
                            onClick = { if (!isRefreshingPanel) onRefreshPanelConfig() },
                            modifier = Modifier.onFocusChanged { refreshFocused = it.isFocused },
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = Color.White.copy(alpha = 0.08f),
                                focusedContainerColor = Color.White
                            ),
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                            border = ClickableSurfaceDefaults.border(
                                focusedBorder = Border(BorderStroke(2.dp, Color.White))
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isRefreshingPanel) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = if (refreshFocused) Color.Black else Color.White
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = null,
                                        tint = if (refreshFocused) Color.Black else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = "Sync Panel",
                                    color = if (refreshFocused) Color.Black else Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = onRunProxyTest,
                            enabled = !isTestingProxy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color(0xFF04131E)
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isTestingProxy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF04131E)
                                )
                            } else {
                                Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isTestingProxy) "Testing…" else "Test SOCKS5 Proxy",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }

                        OutlinedButton(
                            onClick = onRefreshPanelConfig,
                            enabled = !isRefreshingPanel,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sync Panel", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Test Result Box
                if (proxyTestResult != null) {
                    val resultColor = if (proxyTestResult.success) Color(0xFF22C55E) else Color(0xFFEF4444)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(resultColor.copy(alpha = 0.12f))
                            .border(1.dp, resultColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (proxyTestResult.success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = resultColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = proxyTestResult.statusMessage,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        ProxyMetricRow("Endpoint", proxyTestResult.proxyEndpoint)
                        proxyTestResult.directIp?.let { ProxyMetricRow("Direct IP", it) }
                        proxyTestResult.proxiedIp?.let {
                            val badge = if (proxyTestResult.isIpChangedThroughProxy) "$it (Routed)" else it
                            ProxyMetricRow("Proxied IP", badge)
                        }
                        proxyTestResult.latencyMs?.let { ProxyMetricRow("SOCKS5 Latency", "${it} ms") }
                        proxyTestResult.xtreamStatusLabel?.let { status ->
                            val label = if (proxyTestResult.xtreamReachable == true) "Reachable ($status)" else "Failed ($status)"
                            ProxyMetricRow("Xtream via Proxy", label)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProxyToggleRowContent(
    title: String,
    subtitle: String,
    checked: Boolean,
    canToggle: Boolean,
    accentColor: Color,
    isFocusedWhiteBg: Boolean
) {
    Row(
        modifier = Modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(
                    if (checked) accentColor.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (checked) Icons.Default.Shield else Icons.Default.ShieldMoon,
                contentDescription = null,
                tint = if (isFocusedWhiteBg) Color.Black else if (checked) accentColor else Color.White.copy(alpha = 0.45f),
                modifier = Modifier.size(22.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (isFocusedWhiteBg) Color.Black else Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Text(
                text = subtitle,
                color = if (isFocusedWhiteBg) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.55f),
                fontSize = 11.5.sp,
                lineHeight = 15.sp
            )
        }

        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = canToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accentColor,
                uncheckedThumbColor = Color.White.copy(alpha = 0.4f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.1f),
                disabledCheckedTrackColor = accentColor.copy(alpha = 0.6f),
                disabledUncheckedTrackColor = Color.White.copy(alpha = 0.06f)
            )
        )
    }
}

@Composable
private fun ProxyMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = Color.White.copy(alpha = 0.6f), fontSize = 11.5.sp)
        Text(text = value, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Dynamic Support & Contact card driven by `meem_control/public_config`
 * (WhatsApp default `+97336144009`, Telegram, Official Website).
 */
@Composable
fun SupportContactCard(
    config: ControlPlaneConfig,
    accentColor: Color,
    isTv: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val whatsappNum = config.resolvedWhatsappNumber()
    val whatsappUrl = config.resolvedWhatsappUrl()
    val telegramUrl = config.resolvedTelegramUrl()
    val websiteUrl = config.resolvedWebsiteUrl()

    if (whatsappNum.isBlank() && telegramUrl == null && websiteUrl == null) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "SUPPORT & CONTACT",
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp
        )

        Surface(
            color = Color.White.copy(alpha = 0.05f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SupportAgent,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = config.supportMessage.ifBlank { ControlPlaneConfig.DEFAULT_SUPPORT_MESSAGE },
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (whatsappNum.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("WhatsApp Support", color = Color.White.copy(alpha = 0.55f), fontSize = 11.5.sp)
                            Text(whatsappNum, color = Color(0xFF4ADE80), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        if (!isTv && whatsappUrl != null) {
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(whatsappUrl)))
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF25D366),
                                    contentColor = Color(0xFF04131E)
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Open WhatsApp", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (telegramUrl != null) {
                    SupportLinkRow(
                        label = "Telegram",
                        url = telegramUrl,
                        isTv = isTv,
                        accentColor = accentColor
                    )
                }

                if (websiteUrl != null) {
                    SupportLinkRow(
                        label = "Website",
                        url = websiteUrl,
                        isTv = isTv,
                        accentColor = accentColor
                    )
                }
            }
        }
    }
}

@Composable
private fun SupportLinkRow(
    label: String,
    url: String,
    isTv: Boolean,
    accentColor: Color
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Default.Language, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
            Column {
                Text(label, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
                Text(url, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (!isTv) {
            OutlinedButton(
                onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                },
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Open", color = accentColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Displays per-username Cross-Device Cloud Sync status (Favorites & Continue Watching)
 * with a manual "Sync Now" button on both Mobile and Android TV Settings → Account.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun CloudProfileSyncCard(
    syncState: UserCloudSyncState,
    onSyncNow: () -> Unit,
    accentColor: Color,
    isTv: Boolean,
    modifier: Modifier = Modifier
) {
    val lastSyncedLabel = remember(syncState.lastSyncedAtMs) {
        if (syncState.lastSyncedAtMs > 0L) {
            SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(syncState.lastSyncedAtMs))
        } else {
            null
        }
    }

    val statusText = when {
        !syncState.isEnabled -> "Disabled by Admin in Control Panel"
        syncState.isSyncing -> "Syncing favorites & watch history..."
        !syncState.errorMessage.isNullOrBlank() -> syncState.errorMessage
        !syncState.statusMessage.isNullOrBlank() -> syncState.statusMessage
        else -> "Syncs Favorites & Continue Watching across devices by username"
    }

    val statusColor = when {
        !syncState.isEnabled -> Color.White.copy(alpha = 0.55f)
        !syncState.errorMessage.isNullOrBlank() -> Color(0xFFF59E0B)
        syncState.lastSyncedAtMs > 0L -> Color(0xFF4ADE80)
        else -> Color.White.copy(alpha = 0.72f)
    }

    Surface(
        color = Color.White.copy(alpha = 0.05f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (syncState.isEnabled) accentColor.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.10f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (syncState.errorMessage == null) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = if (syncState.errorMessage == null) accentColor else Color(0xFFF59E0B),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Cloud Favorites & History Sync",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val profileHint = syncState.usernameKey?.let { "Linked to username @$it (no password stored)" }
                            ?: "Linked by Xtream username only"
                        Text(
                            text = profileHint,
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 11.5.sp
                        )
                    }
                }

                if (syncState.isEnabled) {
                    if (isTv) {
                        var btnFocused by remember { mutableStateOf(false) }
                        TvSurface(
                            onClick = { if (!syncState.isSyncing) onSyncNow() },
                            modifier = Modifier.onFocusChanged { btnFocused = it.isFocused },
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = accentColor.copy(alpha = 0.22f),
                                focusedContainerColor = Color.White
                            ),
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                            border = ClickableSurfaceDefaults.border(
                                border = Border(BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))),
                                focusedBorder = Border(BorderStroke(2.dp, Color.White))
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (syncState.isSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        color = if (btnFocused) Color.Black else accentColor,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = null,
                                        tint = if (btnFocused) Color.Black else accentColor,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Text(
                                    text = if (syncState.isSyncing) "Syncing..." else "Sync Now",
                                    color = if (btnFocused) Color.Black else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { if (!syncState.isSyncing) onSyncNow() },
                            enabled = !syncState.isSyncing,
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (syncState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    color = accentColor,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (syncState.isSyncing) "Syncing..." else "Sync Now",
                                color = accentColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                if (lastSyncedLabel != null && syncState.isEnabled) {
                    Text(
                        text = "Last: $lastSyncedLabel",
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

/**
 * Displays OTA App Update status and a manual "Check for Updates" button connected directly
 * to the MeeM TV Control Panel (`meem_control/public_config`) on both Mobile and Android TV.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun AppUpdatesControlCard(
    currentVersionName: String,
    currentVersionCode: Int,
    isChecking: Boolean,
    updateStatus: String,
    lastCheckTimestamp: Long,
    onCheckForUpdates: () -> Unit,
    accentColor: Color,
    isTv: Boolean,
    modifier: Modifier = Modifier
) {
    val lastCheckedLabel = remember(lastCheckTimestamp) {
        if (lastCheckTimestamp > 0L) {
            SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(lastCheckTimestamp))
        } else {
            null
        }
    }

    Surface(
        color = Color.White.copy(alpha = 0.05f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Updates (OTA)",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Installed: v$currentVersionName (build $currentVersionCode)",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp
                    )
                }

                if (isTv) {
                    var focused by remember { mutableStateOf(false) }
                    TvSurface(
                        onClick = { if (!isChecking) onCheckForUpdates() },
                        modifier = Modifier.onFocusChanged { focused = it.isFocused },
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = accentColor.copy(alpha = 0.22f),
                            focusedContainerColor = Color.White
                        ),
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                        border = ClickableSurfaceDefaults.border(
                            border = Border(BorderStroke(1.dp, accentColor.copy(alpha = 0.5f))),
                            focusedBorder = Border(BorderStroke(2.dp, Color.White))
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    color = if (focused) Color.Black else accentColor,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = if (focused) Color.Black else accentColor,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = if (isChecking) "Checking..." else "Check for Updates",
                                color = if (focused) Color.Black else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = { if (!isChecking) onCheckForUpdates() },
                        enabled = !isChecking,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (isChecking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = Color.Black,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = if (isChecking) "Checking..." else "Check for Updates",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = updateStatus,
                    color = if (updateStatus.contains("available", ignoreCase = true)) accentColor else Color.White.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                if (lastCheckedLabel != null) {
                    Text(
                        text = "Checked: $lastCheckedLabel",
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}
