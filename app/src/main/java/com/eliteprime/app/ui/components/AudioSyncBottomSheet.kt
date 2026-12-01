package com.eliteprime.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import com.eliteprime.app.R
import com.eliteprime.app.data.model.CommentaryAudioSource
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioSyncBottomSheet(
    sources: List<CommentaryAudioSource>,
    selectedSource: CommentaryAudioSource,
    currentDelaySeconds: Int,
    onSourceSelected: (CommentaryAudioSource) -> Unit,
    onAdjustDelay: (Int) -> Unit,
    onSaveSync: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val layoutDirection = LocalLayoutDirection.current

    if (isTv) {
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF111622),
                    border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.4f)),
                    modifier = modifier
                        .widthIn(min = 420.dp, max = 580.dp)
                        .padding(24.dp)
                ) {
                    AudioSyncContent(
                        sources = sources,
                        selectedSource = selectedSource,
                        currentDelaySeconds = currentDelaySeconds,
                        onSourceSelected = onSourceSelected,
                        onAdjustDelay = onAdjustDelay,
                        onSaveSync = onSaveSync,
                        onDismissRequest = onDismissRequest,
                        isTv = true
                    )
                }
            }
        }
    } else {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            ModalBottomSheet(
                onDismissRequest = onDismissRequest,
                containerColor = Color(0xFF111622),
                scrimColor = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                dragHandle = {
                    Box(
                        modifier = Modifier
                            .padding(top = 10.dp, bottom = 6.dp)
                            .width(40.dp)
                            .height(4.dp)
                            .background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(2.dp))
                    )
                },
                modifier = modifier
            ) {
                AudioSyncContent(
                    sources = sources,
                    selectedSource = selectedSource,
                    currentDelaySeconds = currentDelaySeconds,
                    onSourceSelected = onSourceSelected,
                    onAdjustDelay = onAdjustDelay,
                    onSaveSync = onSaveSync,
                    onDismissRequest = onDismissRequest,
                    isTv = false
                )
            }
        }
    }
}

@Composable
private fun AudioSyncContent(
    sources: List<CommentaryAudioSource>,
    selectedSource: CommentaryAudioSource,
    currentDelaySeconds: Int,
    onSourceSelected: (CommentaryAudioSource) -> Unit,
    onAdjustDelay: (Int) -> Unit,
    onSaveSync: () -> Unit,
    onDismissRequest: () -> Unit,
    isTv: Boolean
) {
    val firstItemFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (isTv) {
            delay(150)
            try {
                firstItemFocusRequester.requestFocus()
            } catch (_: Exception) {}
            delay(250)
            try {
                firstItemFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (isTv) 22.dp else 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(Color(0xFF00E5FF).copy(alpha = 0.15f), CircleShape)
                        .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.audio_sync_sheet_title),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Alternative Commentary & Audio Sync",
                        color = Color(0xFFA0A5B5),
                        fontSize = 11.sp
                    )
                }
            }

            if (isTv) {
                var isCloseBtnFocused by remember { mutableStateOf(false) }
                TvSurface(
                    onClick = onDismissRequest,
                    modifier = Modifier
                        .size(36.dp)
                        .onFocusChanged { isCloseBtnFocused = it.isFocused },
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.08f),
                        focusedContainerColor = Color.White
                    ),
                    shape = ClickableSurfaceDefaults.shape(CircleShape),
                    border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(2.dp, Color.White)))
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.generic_close),
                            tint = if (isCloseBtnFocused) Color.Black else Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            } else {
                IconButton(
                    onClick = onDismissRequest,
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color.White.copy(alpha = 0.08f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.generic_close),
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = Color(0xFF00E5FF).copy(alpha = 0.2f))

        // List of Sources
        Text(
            text = stringResource(R.string.audio_sync_sources),
            color = Color(0xFFA0A5B5),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = if (isTv) 200.dp else 220.dp)
        ) {
            items(sources) { source ->
                val isSelected = source.id == selectedSource.id
                val isFirst = source == sources.firstOrNull()
                CommentarySourceItem(
                    source = source,
                    isSelected = isSelected,
                    focusRequester = if (isFirst) firstItemFocusRequester else null,
                    onClick = { onSourceSelected(source) },
                    isTv = isTv
                )
            }
        }

        HorizontalDivider(color = Color(0xFF00E5FF).copy(alpha = 0.2f))

        // Delay Control Section
        Text(
            text = stringResource(R.string.audio_sync_delay_control),
            color = Color(0xFFA0A5B5),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF181F2E),
            border = BorderStroke(
                1.5.dp,
                if (currentDelaySeconds != 0) Color(0xFF00E5FF) else Color(0x3300E5FF)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val formattedDelay = if (currentDelaySeconds > 0) "+$currentDelaySeconds" else "$currentDelaySeconds"
                Text(
                    text = stringResource(R.string.audio_sync_delay_sec, formattedDelay),
                    color = if (currentDelaySeconds != 0) Color(0xFF00E5FF) else Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(
                        when {
                            currentDelaySeconds > 0 -> R.string.audio_sync_delay_positive
                            currentDelaySeconds < 0 -> R.string.audio_sync_delay_negative
                            else -> R.string.audio_sync_delay_zero
                        }
                    ),
                    color = Color(0xFFA0A5B5),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DelayStepButton(label = "-5s", onClick = { onAdjustDelay(-5) }, modifier = Modifier.weight(1f), isTv = isTv)
            DelayStepButton(label = "-1s", onClick = { onAdjustDelay(-1) }, modifier = Modifier.weight(1f), isTv = isTv)
            DelayStepButton(
                label = "0s",
                onClick = { onAdjustDelay(-currentDelaySeconds) },
                modifier = Modifier.weight(1f),
                isReset = true,
                isTv = isTv
            )
            DelayStepButton(label = "+1s", onClick = { onAdjustDelay(1) }, modifier = Modifier.weight(1f), isTv = isTv)
            DelayStepButton(label = "+5s", onClick = { onAdjustDelay(5) }, modifier = Modifier.weight(1f), isTv = isTv)
        }

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = if (isTv) 4.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isTv) {
                var isSaveFocused by remember { mutableStateOf(false) }
                TvSurface(
                    onClick = {
                        onSaveSync()
                        onDismissRequest()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .onFocusChanged { isSaveFocused = it.isFocused },
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color(0xFF00E5FF),
                        focusedContainerColor = Color.White
                    ),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                    border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(2.dp, Color.White)))
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.audio_sync_save),
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }

                var isCloseFocused by remember { mutableStateOf(false) }
                TvSurface(
                    onClick = onDismissRequest,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .onFocusChanged { isCloseFocused = it.isFocused },
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.08f),
                        focusedContainerColor = Color.White.copy(alpha = 0.25f)
                    ),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                    border = ClickableSurfaceDefaults.border(
                        border = Border(BorderStroke(1.dp, Color(0x40FFFFFF))),
                        focusedBorder = Border(BorderStroke(2.dp, Color.White))
                    )
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.generic_close),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }
            } else {
                Button(
                    onClick = {
                        onSaveSync()
                        onDismissRequest()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF00E5FF),
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Text(
                        text = stringResource(R.string.audio_sync_save),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onDismissRequest,
                    border = BorderStroke(1.dp, Color(0x40FFFFFF)),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Text(
                        text = stringResource(R.string.generic_close),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentarySourceItem(
    source: CommentaryAudioSource,
    isSelected: Boolean,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
    isTv: Boolean = false
) {
    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        TvSurface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { isFocused = it.isFocused },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (isSelected) Color(0x3300E5FF) else Color(0xFF181F2E),
                focusedContainerColor = Color(0xFF00E5FF).copy(alpha = 0.35f)
            ),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) Color(0xFF00E5FF) else Color(0x26FFFFFF))),
                focusedBorder = Border(BorderStroke(2.dp, Color.White))
            )
        ) {
            CommentarySourceItemRow(source = source, isSelected = isSelected, isFocused = isFocused)
        }
    } else {
        Surface(
            onClick = onClick,
            color = if (isSelected) Color(0x2600E5FF) else Color(0xFF181F2E),
            border = BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) Color(0xFF00E5FF) else Color(0x26FFFFFF)
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            CommentarySourceItemRow(source = source, isSelected = isSelected, isFocused = false)
        }
    }
}

@Composable
private fun CommentarySourceItemRow(
    source: CommentaryAudioSource,
    isSelected: Boolean,
    isFocused: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (source.isDefault) Icons.Default.GraphicEq else Icons.Default.Mic,
                contentDescription = null,
                tint = if (isSelected || isFocused) Color(0xFF00E5FF) else Color(0xFFA0A5B5),
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = source.name,
                    color = if (isSelected || isFocused) Color(0xFF00E5FF) else Color.White,
                    fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 13.5.sp
                )
                if (!source.isDefault && source.streamUrl.isNotBlank()) {
                    Text(
                        text = source.streamUrl.substringAfterLast('/'),
                        color = Color(0xFFA0A5B5),
                        fontSize = 11.sp
                    )
                }
            }
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .background(Color(0xFF00E5FF), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun DelayStepButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isReset: Boolean = false,
    isTv: Boolean = false
) {
    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        TvSurface(
            onClick = onClick,
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (isReset) Color(0xFF00E5FF).copy(alpha = 0.2f) else Color(0xFF181F2E),
                focusedContainerColor = Color.White
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, Color(0x3300E5FF))),
                focusedBorder = Border(BorderStroke(2.dp, Color.White))
            ),
            modifier = modifier
                .height(40.dp)
                .onFocusChanged { isFocused = it.isFocused }
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (isFocused) Color.Black else if (isReset) Color(0xFF00E5FF) else Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp
                )
            }
        }
    } else {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(8.dp),
            color = if (isReset) Color(0xFF00E5FF).copy(alpha = 0.15f) else Color(0xFF181F2E),
            border = BorderStroke(1.dp, Color(0x3300E5FF)),
            modifier = modifier.height(38.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (isReset) Color(0xFF00E5FF) else Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }
    }
}
