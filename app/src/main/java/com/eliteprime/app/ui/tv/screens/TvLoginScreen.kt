package com.eliteprime.app.ui.tv.screens

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import com.eliteprime.app.R
import com.eliteprime.app.ui.components.ArenaLiveLogo
import com.eliteprime.app.ui.screens.login.LoginState
import com.eliteprime.app.ui.screens.login.LoginViewModel
import com.eliteprime.app.ui.screens.login.SyncProgress
import com.eliteprime.app.ui.screens.login.SyncStage
import com.eliteprime.app.ui.tv.core.TvColors
import com.eliteprime.app.ui.tv.core.TvSurfaceCard
import kotlinx.coroutines.delay
import java.util.Locale

private val ArenaOrange = Color(0xFFFF6029)

@Composable
fun TvLoginScreen(
    onLoginSuccess: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel()
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val state by viewModel.loginState.collectAsState()
    val syncProgress by viewModel.syncProgress.collectAsState()
    val pairingState by viewModel.pairingState.collectAsState()
    val isSecureEnabled by viewModel.isSecureConnectionEnabled.collectAsState()

    val loginButtonFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state) {
        if (state is LoginState.Success) {
            onLoginSuccess()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.startQrPairing()
        // Delay to ensure layout is ready before requesting focus
        delay(500)
        loginButtonFocusRequester.requestFocus()
    }

    val isAr = remember {
        (AppCompatDelegate.getApplicationLocales()[0]?.language ?: Locale.getDefault().language)
            .equals("ar", ignoreCase = true)
    }
    val layoutDirection = if (isAr) LayoutDirection.Rtl else LayoutDirection.Ltr

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Background),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 1040.dp)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                color = Color.Black.copy(alpha = 0.70f),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 36.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(48.dp)
                ) {
                    // ── Manual login Form ──────────────────────────────────
                    Box(modifier = Modifier.weight(1.1f)) {
                        if (state is LoginState.Loading) {
                            TvSyncProgressView(syncProgress)
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ArenaLiveLogo(textSize = 26.sp)

                                    Text(
                                        text = stringResource(R.string.login_title),
                                        color = ArenaOrange,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 20.sp,
                                        letterSpacing = 0.5.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                TvLoginTextField(
                                    value = username,
                                    onValueChange = { username = it },
                                    label = stringResource(R.string.login_username),
                                    icon = Icons.Default.Person
                                )

                                TvLoginTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = stringResource(R.string.login_password),
                                    icon = Icons.Default.Lock,
                                    isPassword = true,
                                    passwordVisible = passwordVisible,
                                    onTogglePasswordVisible = { passwordVisible = !passwordVisible }
                                )

                                // Login + VPN row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    var isLoginFocused by remember { mutableStateOf(false) }
                                    TvSurfaceCard(
                                        onClick = { viewModel.login(username, password) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(56.dp)
                                            .focusRequester(loginButtonFocusRequester)
                                            .onFocusChanged { isLoginFocused = it.isFocused },
                                        colors = ClickableSurfaceDefaults.colors(
                                            containerColor = ArenaOrange,
                                            focusedContainerColor = Color(0xFFFF4E10)
                                        ),
                                        border = ClickableSurfaceDefaults.border(
                                            focusedBorder = Border(BorderStroke(3.dp, ArenaOrange)),
                                            border = Border(BorderStroke(1.dp, ArenaOrange.copy(alpha = 0.5f)))
                                        ),
                                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f)
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = stringResource(R.string.login_btn),
                                                color = Color.White,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 17.sp
                                            )
                                        }
                                    }

                                    TvVpnToggle(
                                        isEnabled = isSecureEnabled,
                                        onToggle = { viewModel.setSecureConnectionEnabled(it) },
                                        modifier = Modifier.weight(0.7f).height(56.dp)
                                    )
                                }

                                (state as? LoginState.Error)?.let {
                                    TvErrorBanner(it.message)
                                }
                            }
                        }
                    }

                    // ── Separator ───────────────────────────────────────────
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(320.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.White.copy(alpha = 0.12f), Color.Transparent)
                                )
                            )
                    )

                    // ── RIGHT: QR pairing & Store Website Info ───────────────
                    Column(
                        modifier = Modifier.weight(0.9f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        pairingState.qrBitmap?.let { bitmap ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White,
                                modifier = Modifier.size(150.dp)
                            ) {
                                Box(modifier = Modifier.padding(10.dp)) {
                                    Image(
                                        bitmap = bitmap.asImageBitmap(),
                                        contentDescription = "QR Code",
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = stringResource(R.string.login_qr_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = stringResource(R.string.login_qr_msg),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.55f),
                                textAlign = TextAlign.Center,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )

                            // Resized Network Message status pill
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Wifi,
                                        contentDescription = null,
                                        tint = ArenaOrange,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.login_qr_footer),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.75f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Store Website Info Card - RTL with website badge placed below
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = Color(0xFFFF6029).copy(alpha = 0.10f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color(0xFFFF6029).copy(alpha = 0.35f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .background(Color(0xFFFF6029).copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ShoppingCart,
                                                contentDescription = null,
                                                tint = ArenaOrange,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.login_no_subscription),
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.5.sp
                                            )
                                            Text(
                                                text = stringResource(R.string.login_get_subscription),
                                                color = Color.White.copy(alpha = 0.7f),
                                                fontSize = 10.sp
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = ArenaOrange,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 5.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Arena-lives.com",
                                                color = Color.White,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 11.5.sp,
                                                letterSpacing = 0.5.sp
                                            )
                                        }
                                    }
                                }
                            }
                        } ?: run {
                            CircularProgressIndicator(
                                color = ArenaOrange,
                                modifier = Modifier.size(44.dp),
                                strokeWidth = 3.5.dp
                            )
                            Text(
                                stringResource(R.string.login_qr_generating),
                                color = Color.White.copy(alpha = 0.5f),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 16.dp)
                            )
                        }
                }
            }
        }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════════
// Sub-components
// ═════════════════════════════════════════════════════════════════════════════

@Composable
private fun TvLoginTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePasswordVisible: (() -> Unit)? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    var isEditing by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current
    
    val textFieldFocusRequester = remember { FocusRequester() }
    val toggleFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isFocused) {
        if (!isFocused) {
            isEditing = false
        }
    }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            // Delay slightly to ensure recomposition (readOnly = false) has applied
            delay(100)
            keyboardController?.show()
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .focusRequester(textFieldFocusRequester)
                .onFocusChanged { 
                    isFocused = it.isFocused
                    if (!it.isFocused) {
                        isEditing = false
                    }
                }
                .onKeyEvent { keyEvent ->
                    if (isFocused && !isEditing) {
                        if (keyEvent.type == KeyEventType.KeyUp) {
                            when (keyEvent.key) {
                                Key.DirectionCenter, Key.Enter -> {
                                    isEditing = true
                                    return@onKeyEvent true
                                }
                            }
                        } else if (keyEvent.type == KeyEventType.KeyDown) {
                            if ((keyEvent.key == Key.DirectionLeft || keyEvent.key == Key.DirectionRight) && isPassword && onTogglePasswordVisible != null) {
                                toggleFocusRequester.requestFocus()
                                return@onKeyEvent true
                            }
                        }
                    }
                    false
                },
            readOnly = !isEditing,
            label = {
                Text(
                    label,
                    color = if (isFocused) ArenaOrange else Color.White.copy(alpha = 0.4f)
                )
            },
            leadingIcon = {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (isFocused) ArenaOrange else Color.White.copy(alpha = 0.35f)
                )
            },
            visualTransformation = if (isPassword && !passwordVisible) PasswordVisualTransformation()
                else VisualTransformation.None,
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = ArenaOrange,
                unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                focusedContainerColor = Color.White.copy(alpha = 0.05f),
                unfocusedContainerColor = Color.White.copy(alpha = 0.03f),
                cursorColor = ArenaOrange
            ),
            shape = RoundedCornerShape(12.dp),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                textAlign = TextAlign.Start,
                textDirection = TextDirection.Content
            )
        )

        if (isPassword && onTogglePasswordVisible != null) {
            var isToggleFocused by remember { mutableStateOf(false) }
            TvSurfaceCard(
                onClick = onTogglePasswordVisible,
                modifier = Modifier
                    .size(56.dp)
                    .focusRequester(toggleFocusRequester)
                    .onFocusChanged { isToggleFocused = it.isFocused }
                    .onKeyEvent { keyEvent ->
                        if (isToggleFocused && keyEvent.type == KeyEventType.KeyDown && (keyEvent.key == Key.DirectionLeft || keyEvent.key == Key.DirectionRight)) {
                            textFieldFocusRequester.requestFocus()
                            return@onKeyEvent true
                        }
                        false
                    },
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = if (isToggleFocused) Color.White else Color.White.copy(alpha = 0.05f),
                    focusedContainerColor = Color.White
                ),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Default.VisibilityOff
                            else Icons.Default.Visibility,
                        contentDescription = null,
                        tint = if (isToggleFocused) Color.Black else Color.White.copy(alpha = 0.4f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TvVpnToggle(
    isEnabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = { onToggle(!isEnabled) },
        modifier = modifier.onFocusChanged { isFocused = it.isFocused },
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.05f),
            focusedContainerColor = Color.White
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                if (isEnabled) Icons.Default.Shield else Icons.Default.ShieldMoon,
                contentDescription = null,
                tint = if (isEnabled) ArenaOrange else Color.White.copy(alpha = 0.4f),
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = "VPN",
                color = if (isFocused) Color.Black else Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            Switch(
                checked = isEnabled,
                onCheckedChange = null,
                modifier = Modifier.scale(0.8f),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ArenaOrange,
                    uncheckedThumbColor = Color.White.copy(alpha = 0.4f),
                    uncheckedTrackColor = Color.White.copy(alpha = 0.1f)
                )
            )
        }
    }
}

@Composable
private fun TvErrorBanner(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFFEF5350).copy(alpha = 0.12f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = Color(0xFFEF5350),
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = text,
                color = Color(0xFFEF5350),
                fontSize = 14.sp,
                textAlign = TextAlign.Start,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TvSyncProgressView(progress: SyncProgress) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.progressPercent.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "tvSyncProgressAnimation"
    )

    val minutes = progress.elapsedSeconds / 60
    val seconds = progress.elapsedSeconds % 60
    val formattedTime = String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        // 1. Central Ring with Glowing Progress & Percentage
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(120.dp)
        ) {
            // Ambient Radial Glow
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(ArenaOrange.copy(alpha = 0.25f), Color.Transparent)
                        ),
                        CircleShape
                    )
            )

            // Background Track
            CircularProgressIndicator(
                progress = { 1f },
                color = Color.White.copy(alpha = 0.08f),
                strokeWidth = 7.dp,
                modifier = Modifier.fillMaxSize()
            )

            // Active Progress Ring
            CircularProgressIndicator(
                progress = { animatedProgress },
                color = ArenaOrange,
                strokeWidth = 7.dp,
                strokeCap = StrokeCap.Round,
                modifier = Modifier.fillMaxSize()
            )

            // Center Content: Percentage
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "${(animatedProgress * 100).toInt()}%",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 24.sp,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = if (animatedProgress >= 1f) stringResource(R.string.sync_completed_fem) else stringResource(R.string.sync_in_progress),
                    color = ArenaOrange,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp
                )
            }
        }

        // 2. Status message & Elapsed Time Pill
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = progress.statusMessage.ifEmpty { stringResource(R.string.sync_processing_fallback) },
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                textAlign = TextAlign.Center
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccessTime,
                        contentDescription = null,
                        tint = ArenaOrange,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.sync_elapsed_time, formattedTime),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 3. Stage Stepper Bar (4 Stages: Categories, Live, Movies, Series)
        val stageChevron = if (LocalLayoutDirection.current == LayoutDirection.Rtl) Icons.Default.ChevronLeft else Icons.Default.ChevronRight
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color.White.copy(alpha = 0.04f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvSyncStagePill(stringResource(R.string.sync_stage_categories), progress.stage >= SyncStage.LIVE_CHANNELS, progress.stage == SyncStage.CATEGORIES)
                Icon(stageChevron, null, tint = Color.White.copy(alpha = 0.2f), modifier = Modifier.size(16.dp))
                TvSyncStagePill(stringResource(R.string.sync_stage_live), progress.stage >= SyncStage.MOVIES, progress.stage == SyncStage.LIVE_CHANNELS)
                Icon(stageChevron, null, tint = Color.White.copy(alpha = 0.2f), modifier = Modifier.size(16.dp))
                TvSyncStagePill(stringResource(R.string.sync_stage_movies), progress.stage >= SyncStage.SERIES, progress.stage == SyncStage.MOVIES)
                Icon(stageChevron, null, tint = Color.White.copy(alpha = 0.2f), modifier = Modifier.size(16.dp))
                TvSyncStagePill(stringResource(R.string.sync_stage_series), progress.stage >= SyncStage.FINALIZING, progress.stage == SyncStage.SERIES)
            }
        }

        // 4. Live Counters in 3 Sleek Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TvSyncCounterCard(
                title = stringResource(R.string.login_count_live),
                count = progress.liveCount,
                icon = Icons.Default.Tv,
                isActive = progress.stage == SyncStage.LIVE_CHANNELS,
                modifier = Modifier.weight(1f)
            )
            TvSyncCounterCard(
                title = stringResource(R.string.login_count_movies),
                count = progress.movieCount,
                icon = Icons.Default.Movie,
                isActive = progress.stage == SyncStage.MOVIES,
                modifier = Modifier.weight(1f)
            )
            TvSyncCounterCard(
                title = stringResource(R.string.login_count_series),
                count = progress.seriesCount,
                icon = Icons.Default.VideoLibrary,
                isActive = progress.stage == SyncStage.SERIES,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TvSyncStagePill(
    label: String,
    isDone: Boolean,
    isActive: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(
                    when {
                        isDone -> Color(0xFF4CAF50)
                        isActive -> ArenaOrange
                        else -> Color.White.copy(alpha = 0.2f)
                    },
                    CircleShape
                )
        )
        Text(
            text = label,
            color = when {
                isDone -> Color.White.copy(alpha = 0.9f)
                isActive -> ArenaOrange
                else -> Color.White.copy(alpha = 0.45f)
            },
            fontSize = 11.sp,
            fontWeight = if (isActive) FontWeight.Black else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TvSyncCounterCard(
    title: String,
    count: Int,
    icon: ImageVector,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = if (isActive) ArenaOrange.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (isActive) ArenaOrange.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.08f)
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isActive) ArenaOrange else Color.White.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = String.format(Locale.getDefault(), "%,d", count),
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 16.sp
            )
            Text(
                text = title,
                color = if (isActive) ArenaOrange else Color.White.copy(alpha = 0.5f),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}