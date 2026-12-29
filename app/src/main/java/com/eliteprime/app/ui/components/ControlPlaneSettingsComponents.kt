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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShieldMoon
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eliteprime.app.R
import com.eliteprime.app.data.repository.UserCloudSyncState
import com.eliteprime.app.domain.model.ControlPlaneConfig
import com.eliteprime.app.domain.model.ProxyTestResult
import com.eliteprime.app.domain.model.Socks5ProxyConfig
import com.eliteprime.app.ui.screens.settings.SettingsActionPill
import com.eliteprime.app.ui.screens.settings.SettingsCapsuleToggle
import com.eliteprime.app.ui.screens.settings.SettingsGroupCard
import com.eliteprime.app.ui.screens.settings.SettingsGroupRow
import com.eliteprime.app.ui.screens.settings.SettingsPalette
import com.eliteprime.app.ui.screens.settings.SettingsPillBadge
import com.eliteprime.app.ui.screens.settings.SettingsRowDivider
import com.eliteprime.app.ui.screens.settings.SettingsSectionHeader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Reusable SOCKS5 Proxy control & live connection verification card for both Mobile and Android TV.
 * Links directly to `meem_control/public_config` + auth-protected `meem_control/proxy_config`.
 */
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
            "Forced ON by Admin · ${proxyConfig.maskedEndpoint()}"
        effectiveChecked ->
            "Active · Routing via ${proxyConfig.maskedEndpoint()}"
        else ->
            "Ready · ${proxyConfig.maskedEndpoint()}"
    }

    val badgeLabel = when {
        !isAvailable -> "OFFLINE"
        isForced -> "FORCED ON"
        effectiveChecked -> "ACTIVE"
        else -> "READY"
    }
    val badgeColor = when {
        !isAvailable -> SettingsPalette.TextMuted
        effectiveChecked -> SettingsPalette.Success
        else -> SettingsPalette.TextSecondary
    }
    val authLabel = if (proxyConfig.username.isNotBlank()) "Auth: User/Pass" else "Auth: None"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingsSectionHeader(
            title = "SOCKS5 Proxy Routing",
            trailing = {
                SettingsPillBadge(
                    text = badgeLabel,
                    textColor = badgeColor,
                    containerColor = badgeColor.copy(alpha = 0.14f),
                    dotColor = badgeColor
                )
            }
        )

        SettingsGroupCard(
            borderColor = if (effectiveChecked) SettingsPalette.AccentBorder else SettingsPalette.Hairline
        ) {
            // Row 1: Primary SOCKS5 Toggle
            SettingsGroupRow(
                title = "SOCKS5 Proxy Connection",
                subtitle = "$statusText · $authLabel",
                icon = if (effectiveChecked) Icons.Default.Shield else Icons.Default.ShieldMoon,
                iconTint = if (effectiveChecked) accentColor else SettingsPalette.TextMuted,
                enabled = isAvailable,
                isTv = isTv,
                onClick = { if (canUserToggle) onToggleUserEnabled(!isUserEnabled) },
                trailing = {
                    SettingsCapsuleToggle(
                        checked = effectiveChecked,
                        enabled = canUserToggle,
                        accentColor = accentColor
                    )
                }
            )

            SettingsRowDivider(startIndent = 16.dp)

            // Row 2: Live Verification & Sync Actions
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Connection Verification",
                            color = SettingsPalette.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Pulls latest Control Panel config and checks Direct IP vs SOCKS5 IP + Xtream reachability.",
                            color = SettingsPalette.TextMuted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SettingsActionPill(
                        label = if (isTestingProxy) "Testing…" else "Test SOCKS5 Proxy",
                        icon = Icons.Default.NetworkCheck,
                        isPrimary = true,
                        isTv = isTv,
                        enabled = !isTestingProxy,
                        isLoading = isTestingProxy,
                        onClick = onRunProxyTest
                    )
                    SettingsActionPill(
                        label = "Sync Panel",
                        icon = Icons.Default.Refresh,
                        isPrimary = false,
                        isTv = isTv,
                        enabled = !isRefreshingPanel,
                        isLoading = isRefreshingPanel,
                        onClick = onRefreshPanelConfig
                    )
                }

                // Telemetry Result Box
                if (proxyTestResult != null) {
                    val resultColor = if (proxyTestResult.success) SettingsPalette.Success else SettingsPalette.Danger
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(resultColor.copy(alpha = 0.09f))
                            .border(1.dp, resultColor.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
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
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = proxyTestResult.statusMessage,
                                color = SettingsPalette.TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        ProxyMetricRow("Endpoint", proxyTestResult.proxyEndpoint)
                        proxyTestResult.directIp?.let { ProxyMetricRow("Direct IP", it) }
                        proxyTestResult.proxiedIp?.let {
                            val badge = if (proxyTestResult.isIpChangedThroughProxy) "$it (Routed)" else it
                            ProxyMetricRow("Proxied IP", badge)
                        }
                        proxyTestResult.latencyMs?.let { ProxyMetricRow("SOCKS5 Latency", "$it ms") }
                        proxyTestResult.xtreamStatusLabel?.let { status ->
                            val label = if (proxyTestResult.xtreamReachable == true) "Reachable ($status)" else "Failed ($status)"
                            ProxyMetricRow("Xtream via Proxy", label)
                        }
                    }
                }
            }
        }

        // Auth Warning banner (only when needed)
        if (!proxyAuthWarning.isNullOrBlank()) {
            Surface(
                color = SettingsPalette.WarningSoft,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SettingsPalette.Warning.copy(alpha = 0.35f)),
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
                        tint = SettingsPalette.Warning,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = proxyAuthWarning,
                        color = Color(0xFFFDE68A),
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ProxyMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = SettingsPalette.TextMuted, fontSize = 11.5.sp)
        Text(text = value, color = SettingsPalette.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Dynamic Support & Contact card driven by `meem_control/public_config`.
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
        SettingsSectionHeader(title = "Support & Contact")

        SettingsGroupCard {
            // Header note
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SettingsPalette.AccentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SupportAgent,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = config.supportMessage.ifBlank { ControlPlaneConfig.DEFAULT_SUPPORT_MESSAGE },
                    color = SettingsPalette.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 18.sp
                )
            }

            if (whatsappNum.isNotBlank()) {
                SettingsRowDivider(startIndent = 16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("WhatsApp Support", color = SettingsPalette.TextMuted, fontSize = 11.5.sp)
                        Text(
                            text = whatsappNum,
                            color = SettingsPalette.Success,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!isTv && whatsappUrl != null) {
                        SettingsActionPill(
                            label = "Open WhatsApp",
                            isPrimary = true,
                            isTv = false,
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(whatsappUrl)))
                                }
                            }
                        )
                    }
                }
            }

            if (telegramUrl != null) {
                SettingsRowDivider(startIndent = 16.dp)
                SupportLinkRow(
                    label = "Telegram",
                    url = telegramUrl,
                    isTv = isTv,
                    accentColor = accentColor
                )
            }

            if (websiteUrl != null) {
                SettingsRowDivider(startIndent = 16.dp)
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

@Composable
private fun SupportLinkRow(
    label: String,
    url: String,
    isTv: Boolean,
    accentColor: Color
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Default.Language, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(label, color = SettingsPalette.TextMuted, fontSize = 11.sp)
                Text(
                    text = url,
                    color = SettingsPalette.TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!isTv) {
            SettingsActionPill(
                label = "Open",
                isPrimary = false,
                isTv = false,
                onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                }
            )
        }
    }
}

/**
 * Displays per-username Cross-Device Cloud Sync status (Favorites & Continue Watching)
 * with a manual "Sync Now" pill button on both Mobile and Android TV Settings → Account.
 */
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
        !syncState.isEnabled -> stringResource(R.string.cloud_sync_disabled)
        syncState.isSyncing -> stringResource(R.string.cloud_sync_syncing_desc)
        !syncState.errorMessage.isNullOrBlank() -> syncState.errorMessage
        !syncState.statusMessage.isNullOrBlank() -> syncState.statusMessage
        else -> stringResource(R.string.cloud_sync_idle_desc)
    }

    val statusColor = when {
        !syncState.isEnabled -> SettingsPalette.TextMuted
        !syncState.errorMessage.isNullOrBlank() -> SettingsPalette.Warning
        syncState.lastSyncedAtMs > 0L -> SettingsPalette.Success
        else -> SettingsPalette.TextSecondary
    }

    SettingsGroupCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                if (syncState.errorMessage == null) SettingsPalette.AccentSoft else SettingsPalette.WarningSoft
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (syncState.errorMessage == null) Icons.Default.CloudDone else Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = if (syncState.errorMessage == null) accentColor else SettingsPalette.Warning,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.cloud_sync_title),
                            color = SettingsPalette.TextPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val profileHint = syncState.usernameKey?.let {
                            stringResource(R.string.cloud_sync_linked_user, it)
                        } ?: stringResource(R.string.cloud_sync_linked_default)
                        Text(
                            text = profileHint,
                            color = SettingsPalette.TextMuted,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (syncState.isEnabled) {
                    SettingsActionPill(
                        label = stringResource(
                            if (syncState.isSyncing) R.string.cloud_sync_syncing else R.string.cloud_sync_now
                        ),
                        icon = Icons.Default.Refresh,
                        isPrimary = false,
                        isTv = isTv,
                        enabled = !syncState.isSyncing,
                        isLoading = syncState.isSyncing,
                        onClick = onSyncNow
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (lastSyncedLabel != null && syncState.isEnabled) {
                    Text(
                        text = lastSyncedLabel,
                        color = SettingsPalette.TextMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

/**
 * Displays OTA App Update status and a manual "Check Updates" button connected directly
 * to the MeeM TV Control Panel (`meem_control/public_config`) on both Mobile and Android TV.
 */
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
    val hasUpdate = updateStatus.contains("available", ignoreCase = true)

    SettingsGroupCard(
        modifier = modifier,
        borderColor = if (hasUpdate) SettingsPalette.AccentBorder else SettingsPalette.Hairline
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(SettingsPalette.AccentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Software Updates",
                            color = SettingsPalette.TextPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "v$currentVersionName · build $currentVersionCode",
                            color = SettingsPalette.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                SettingsActionPill(
                    label = if (isChecking) "Checking…" else "Check Updates",
                    icon = Icons.Default.Refresh,
                    isPrimary = hasUpdate,
                    isTv = isTv,
                    enabled = !isChecking,
                    isLoading = isChecking,
                    onClick = onCheckForUpdates
                )
            }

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
                    text = updateStatus,
                    color = if (hasUpdate) accentColor else SettingsPalette.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                if (lastCheckedLabel != null) {
                    Text(
                        text = lastCheckedLabel,
                        color = SettingsPalette.TextMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}
