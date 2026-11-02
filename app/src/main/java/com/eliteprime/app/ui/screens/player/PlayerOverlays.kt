package com.eliteprime.app.ui.screens.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eliteprime.app.R
import com.eliteprime.app.player.PlayerStats

@Composable
fun DiagnosticsOverlay(
    stats: PlayerStats,
    modifier: Modifier = Modifier
) {
    PlayerOverlayPanel(modifier = modifier.width(320.dp)) {
        Column(
            modifier = Modifier
                .padding(18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(Color(0x2600E5FF), CircleShape)
                        .border(1.dp, Color(0x6600E5FF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.player_diagnostics_title),
                    color = Color(0xFF00E5FF),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
            
            HorizontalDivider(color = Color(0x2600E5FF), modifier = Modifier.padding(vertical = 2.dp))
            
            DiagnosticRow(stringResource(R.string.diag_resolution), "${stats.width}x${stats.height}")
            DiagnosticRow(stringResource(R.string.diag_video_codec), stats.videoCodec)
            DiagnosticRow(stringResource(R.string.diag_audio_codec), stats.audioCodec)
            DiagnosticRow(stringResource(R.string.diag_bitrate), "${stats.videoBitrate / 1000} kbps")
            DiagnosticRow(stringResource(R.string.diag_dropped_frames), stats.droppedFrames.toString())
            DiagnosticRow(stringResource(R.string.diag_buffer), "${stats.bufferedDurationMs} ms")
            
            HorizontalDivider(color = Color(0x1AFFFFFF), modifier = Modifier.padding(vertical = 2.dp))
            
            DiagnosticRow(stringResource(R.string.diag_video_decoder), stats.videoDecoderName)
            DiagnosticRow(stringResource(R.string.diag_audio_decoder), stats.audioDecoderName)
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = Color(0xFFA0A5B5), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
        Text(text = value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun PlayerOverlayPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        color = Color(0xFF0C101B).copy(alpha = 0.92f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.35f)),
        tonalElevation = 12.dp
    ) {
        content()
    }
}
