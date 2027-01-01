package com.eliteprime.app.ui.tv.screens

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import coil3.compose.AsyncImage
import com.eliteprime.app.BuildConfig
import com.eliteprime.app.R
import com.eliteprime.app.pairing.ProviderQrPairingStatus
import com.eliteprime.app.ui.components.MeemLogo
import com.eliteprime.app.ui.screens.login.LoginState
import com.eliteprime.app.ui.screens.login.LoginViewModel
import com.eliteprime.app.ui.screens.login.SyncProgress
import com.eliteprime.app.ui.screens.login.SyncStage
import com.eliteprime.app.ui.screens.settings.SettingsCapsuleToggle
import com.eliteprime.app.ui.screens.settings.SettingsGroupCard
import com.eliteprime.app.ui.screens.settings.SettingsPalette
import com.eliteprime.app.ui.screens.settings.SettingsPillBadge
import com.eliteprime.app.ui.theme.LocalControlPlaneConfig
import kotlinx.coroutines.delay
import java.util.Locale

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
    val controlConfig = LocalControlPlaneConfig.current
    val loginBannerUrl = controlConfig.resolvedLoginBannerUrl()

    LaunchedEffect(state) {
        if (state is LoginState.Success) {
            onLoginSuccess()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.startQrPairing()
        delay(400)
        runCatching { loginButtonFocusRequester.requestFocus() }
    }

    val isAr = remember {
        (AppCompatDelegate.getApplicationLocales()[0]?.language ?: Locale.getDefault().language)
            .equals("ar", ignoreCase = true)
    }
    val layoutDirection = if (isAr) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SettingsPalette.CanvasBg)
        ) {
            // Optional subtle Control-Plane remote backdrop
            if (loginBannerUrl != null) {
                AsyncImage(
                    model = loginBannerUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.14f)
                )
            }

            // Full-Bleed Split Editorial Cinema Layout
            Row(modifier = Modifier.fillMaxSize()) {
                // ============================================================
                // LEFT STAGE: MANUAL SIGN-IN / SYNC PROGRESS
                // ============================================================
                Box(
                    modifier = Modifier
                        .weight(0.56f)
                        .fillMaxHeight()
                        .background(SettingsPalette.CanvasBg.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center
                ) {
                    // Ambient top-left teal glow
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .size(340.dp)
                            .offset(x = (-90).dp, y = (-100).dp)
                            .background(
                                remember {
                                    Brush.radialGradient(
                                        colors = listOf(
                                            SettingsPalette.Accent.copy(alpha = 0.12f),
                                            Color.Transparent
                                        )
                                    )
                                }
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 52.dp, vertical = 34.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Top Brand Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MeemLogo(
                                height = 44.dp,
                                maxWidth = 220.dp
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                color = SettingsPalette.TextMuted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        // Center Form or Sync Stage
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            if (state is LoginState.Loading) {
                                TvEditorialSyncProgressView(
                                    progress = syncProgress,
                                    modifier = Modifier.widthIn(max = 460.dp)
                                )
                            } else {
                                Column(
                                    modifier = Modifier.widthIn(max = 440.dp),
                                    verticalArrangement = Arrangement.spacedBy(18.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(
                                            text = stringResource(R.string.login_title),
                                            color = SettingsPalette.TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 28.sp,
                                            letterSpacing = (-0.4).sp
                                        )
                                        Text(
                                            text = stringResource(R.string.login_subtitle),
                                            color = SettingsPalette.TextSecondary,
                                            fontSize = 13.5.sp,
                                            lineHeight = 19.sp
                                        )
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        TvEditorialTextField(
                                            value = username,
                                            onValueChange = { username = it },
                                            label = stringResource(R.string.login_username),
                                            icon = Icons.Default.Person
                                        )

                                        TvEditorialTextField(
                                            value = password,
                                            onValueChange = { password = it },
                                            label = stringResource(R.string.login_password),
                                            icon = Icons.Default.Lock,
                                            isPassword = true,
                                            passwordVisible = passwordVisible,
                                            onTogglePasswordVisible = { passwordVisible = !passwordVisible }
                                        )
                                    }

                                    // Primary CTA + Sleek VPN Toggle Pill Row
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        var isLoginFocused by remember { mutableStateOf(false) }
                                        TvSurface(
                                            onClick = { viewModel.login(username, password) },
                                            modifier = Modifier
                                                .weight(1.15f)
                                                .height(50.dp)
                                                .focusRequester(loginButtonFocusRequester)
                                                .onFocusChanged { isLoginFocused = it.isFocused },
                                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                                            colors = ClickableSurfaceDefaults.colors(
                                                containerColor = SettingsPalette.Accent,
                                                focusedContainerColor = SettingsPalette.AccentBright
                                            ),
                                            shape = ClickableSurfaceDefaults.shape(CircleShape),
                                            border = ClickableSurfaceDefaults.border(
                                                border = Border.None,
                                                focusedBorder = Border(BorderStroke(2.dp, Color.White))
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.login_btn),
                                                    color = SettingsPalette.InkOnAccent,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 15.5.sp
                                                )
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                    contentDescription = null,
                                                    tint = SettingsPalette.InkOnAccent,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                        }

                                        TvEditorialVpnToggle(
                                            isEnabled = isSecureEnabled,
                                            onToggle = { viewModel.setSecureConnectionEnabled(it) },
                                            modifier = Modifier
                                                .weight(0.85f)
                                                .height(50.dp)
                                        )
                                    }

                                    (state as? LoginState.Error)?.let {
                                        TvEditorialErrorBanner(it.message)
                                    }
                                }
                            }
                        }

                        // Quiet Bottom Subscription Note
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = SettingsPalette.TextMuted,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${stringResource(R.string.login_no_subscription)} · ${stringResource(R.string.login_get_subscription)}",
                                color = SettingsPalette.TextMuted,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Crisp Vertical Hairline Divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(SettingsPalette.Hairline)
                )

                // ============================================================
                // RIGHT STAGE: OBSIDIAN QR PAIRING SHOWCASE
                // ============================================================
                Box(
                    modifier = Modifier
                        .weight(0.44f)
                        .fillMaxHeight()
                        .background(SettingsPalette.RailBg),
                    contentAlignment = Alignment.Center
                ) {
                    // Subtle radial spotlight behind QR card
                    Box(
                        modifier = Modifier
                            .size(320.dp)
                            .background(
                                remember {
                                    Brush.radialGradient(
                                        colors = listOf(
                                            SettingsPalette.Accent.copy(alpha = 0.11f),
                                            Color.Transparent
                                        )
                                    )
                                }
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 36.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val isReceiving = pairingState.status == ProviderQrPairingStatus.RECEIVING
                        SettingsPillBadge(
                            text = if (isReceiving) "Receiving from phone…" else stringResource(R.string.login_qr_title),
                            textColor = if (isReceiving) SettingsPalette.AccentBright else SettingsPalette.Success,
                            containerColor = if (isReceiving) SettingsPalette.AccentSoft else SettingsPalette.SuccessSoft,
                            dotColor = if (isReceiving) SettingsPalette.AccentBright else SettingsPalette.Success
                        )

                        Spacer(Modifier.height(22.dp))

                        pairingState.qrBitmap?.let { bitmap ->
                            // Crisp Bezel-Framed QR Card
                            Box(
                                modifier = Modifier
                                    .size(214.dp)
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(SettingsPalette.GroupBg)
                                    .border(1.dp, SettingsPalette.AccentBorder, RoundedCornerShape(26.dp))
                                    .padding(11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Box(modifier = Modifier.padding(10.dp)) {
                                        Image(
                                            bitmap = bitmap.asImageBitmap(),
                                            contentDescription = "QR Code",
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(22.dp))

                            Text(
                                text = stringResource(R.string.login_qr_title),
                                color = SettingsPalette.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                textAlign = TextAlign.Center
                            )

                            Spacer(Modifier.height(6.dp))

                            Text(
                                text = stringResource(R.string.login_qr_msg),
                                color = SettingsPalette.TextSecondary,
                                textAlign = TextAlign.Center,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                modifier = Modifier.widthIn(max = 280.dp)
                            )

                            Spacer(Modifier.height(16.dp))

                            Surface(
                                shape = CircleShape,
                                color = SettingsPalette.GroupBg,
                                border = BorderStroke(1.dp, SettingsPalette.Hairline)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Public,
                                        contentDescription = null,
                                        tint = SettingsPalette.Accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.login_qr_footer),
                                        color = SettingsPalette.TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        } ?: run {
                            Box(
                                modifier = Modifier
                                    .size(214.dp)
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(SettingsPalette.GroupBg)
                                    .border(1.dp, SettingsPalette.Hairline, RoundedCornerShape(26.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = SettingsPalette.Accent,
                                        modifier = Modifier.size(34.dp),
                                        strokeWidth = 3.dp
                                    )
                                    Text(
                                        text = pairingState.message.takeIf {
                                            pairingState.status == ProviderQrPairingStatus.ERROR && !it.isNullOrBlank()
                                        } ?: stringResource(R.string.login_qr_generating),
                                        color = SettingsPalette.TextMuted,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// TV EDITORIAL SUB-COMPONENTS (ZERO SCALE VIBRATION, NON-BLINDING FOCUS)
// ============================================================================

@Composable
private fun TvEditorialTextField(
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
        if (!isFocused) isEditing = false
    }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            delay(100)
            keyboardController?.show()
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .focusRequester(textFieldFocusRequester)
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (!it.isFocused) isEditing = false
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
                            if ((keyEvent.key == Key.DirectionLeft || keyEvent.key == Key.DirectionRight) &&
                                isPassword && onTogglePasswordVisible != null
                            ) {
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
                    color = if (isFocused) SettingsPalette.Accent else SettingsPalette.TextMuted,
                    fontSize = 13.sp
                )
            },
            leadingIcon = {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (isFocused) SettingsPalette.Accent else SettingsPalette.TextMuted,
                    modifier = Modifier.size(19.dp)
                )
            },
            visualTransformation = if (isPassword && !passwordVisible) {
                PasswordVisualTransformation()
            } else {
                VisualTransformation.None
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = SettingsPalette.TextPrimary,
                unfocusedTextColor = SettingsPalette.TextPrimary,
                focusedBorderColor = SettingsPalette.Accent,
                unfocusedBorderColor = SettingsPalette.Hairline,
                focusedContainerColor = SettingsPalette.GroupElevated,
                unfocusedContainerColor = SettingsPalette.GroupBg,
                cursorColor = SettingsPalette.Accent
            ),
            shape = RoundedCornerShape(14.dp),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.sp,
                textAlign = TextAlign.Start,
                textDirection = TextDirection.Content
            )
        )

        if (isPassword && onTogglePasswordVisible != null) {
            var isToggleFocused by remember { mutableStateOf(false) }
            TvSurface(
                onClick = onTogglePasswordVisible,
                modifier = Modifier
                    .size(54.dp)
                    .focusRequester(toggleFocusRequester)
                    .onFocusChanged { isToggleFocused = it.isFocused }
                    .onKeyEvent { keyEvent ->
                        if (isToggleFocused && keyEvent.type == KeyEventType.KeyDown &&
                            (keyEvent.key == Key.DirectionLeft || keyEvent.key == Key.DirectionRight)
                        ) {
                            textFieldFocusRequester.requestFocus()
                            return@onKeyEvent true
                        }
                        false
                    },
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = SettingsPalette.GroupBg,
                    focusedContainerColor = SettingsPalette.FocusSurface
                ),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
                border = ClickableSurfaceDefaults.border(
                    border = Border(BorderStroke(1.dp, SettingsPalette.Hairline)),
                    focusedBorder = Border(BorderStroke(1.6.dp, SettingsPalette.Accent))
                )
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = null,
                        tint = if (isToggleFocused) SettingsPalette.AccentBright else SettingsPalette.TextMuted,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TvEditorialVpnToggle(
    isEnabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    TvSurface(
        onClick = { onToggle(!isEnabled) },
        modifier = modifier.onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isEnabled) SettingsPalette.AccentSoft else SettingsPalette.GroupBg,
            focusedContainerColor = SettingsPalette.FocusSurface
        ),
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                BorderStroke(
                    1.dp,
                    if (isEnabled) SettingsPalette.AccentBorder else SettingsPalette.Hairline
                )
            ),
            focusedBorder = Border(BorderStroke(1.8.dp, SettingsPalette.Accent))
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isEnabled) Icons.Default.Shield else Icons.Default.ShieldMoon,
                    contentDescription = null,
                    tint = if (isEnabled || isFocused) SettingsPalette.Accent else SettingsPalette.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "VPN",
                    color = SettingsPalette.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            SettingsCapsuleToggle(checked = isEnabled)
        }
    }
}

@Composable
private fun TvEditorialErrorBanner(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = SettingsPalette.DangerSoft,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SettingsPalette.Danger.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = SettingsPalette.Danger,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                color = SettingsPalette.Danger,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Start
            )
        }
    }
}

@Composable
private fun TvEditorialSyncProgressView(
    progress: SyncProgress,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.progressPercent.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "tvSyncProgress"
    )
    val minutes = progress.elapsedSeconds / 60
    val seconds = progress.elapsedSeconds % 60
    val formattedTime = String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        // Refined Progress Ring
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(124.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(SettingsPalette.Accent.copy(alpha = 0.2f), Color.Transparent)
                        ),
                        CircleShape
                    )
            )
            CircularProgressIndicator(
                progress = { 1f },
                color = SettingsPalette.GroupElevated,
                strokeWidth = 6.dp,
                modifier = Modifier.fillMaxSize()
            )
            CircularProgressIndicator(
                progress = { animatedProgress },
                color = SettingsPalette.Accent,
                strokeWidth = 6.dp,
                strokeCap = StrokeCap.Round,
                modifier = Modifier.fillMaxSize()
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${(animatedProgress * 100).toInt()}%",
                    color = SettingsPalette.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp
                )
                Text(
                    text = if (animatedProgress >= 1f) {
                        stringResource(R.string.sync_completed_fem)
                    } else {
                        stringResource(R.string.sync_in_progress)
                    },
                    color = SettingsPalette.Accent,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = progress.statusMessage.ifEmpty { stringResource(R.string.sync_processing_fallback) },
                color = SettingsPalette.TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )
            SettingsPillBadge(
                text = stringResource(R.string.sync_elapsed_time, formattedTime),
                textColor = SettingsPalette.TextSecondary,
                containerColor = SettingsPalette.GroupBg,
                borderColor = SettingsPalette.Hairline,
                dotColor = SettingsPalette.Accent
            )
        }

        // 4-Stage Stepper inside unified hairline card
        val stageChevron = if (LocalLayoutDirection.current == LayoutDirection.Rtl) {
            Icons.Default.ChevronLeft
        } else {
            Icons.Default.ChevronRight
        }
        SettingsGroupCard(cornerRadius = 14.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvStageDotLabel(stringResource(R.string.sync_stage_categories), progress.stage >= SyncStage.LIVE_CHANNELS, progress.stage == SyncStage.CATEGORIES)
                Icon(stageChevron, null, tint = SettingsPalette.TextMuted.copy(alpha = 0.4f), modifier = Modifier.size(14.dp))
                TvStageDotLabel(stringResource(R.string.sync_stage_live), progress.stage >= SyncStage.MOVIES, progress.stage == SyncStage.LIVE_CHANNELS)
                Icon(stageChevron, null, tint = SettingsPalette.TextMuted.copy(alpha = 0.4f), modifier = Modifier.size(14.dp))
                TvStageDotLabel(stringResource(R.string.sync_stage_movies), progress.stage >= SyncStage.SERIES, progress.stage == SyncStage.MOVIES)
                Icon(stageChevron, null, tint = SettingsPalette.TextMuted.copy(alpha = 0.4f), modifier = Modifier.size(14.dp))
                TvStageDotLabel(stringResource(R.string.sync_stage_series), progress.stage >= SyncStage.FINALIZING, progress.stage == SyncStage.SERIES)
            }
        }

        // Unified 3-Column Counter Strip
        SettingsGroupCard(cornerRadius = 16.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvSyncStripCell(
                    title = stringResource(R.string.login_count_live),
                    count = progress.liveCount,
                    isActive = progress.stage == SyncStage.LIVE_CHANNELS,
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.width(1.dp).height(28.dp).background(SettingsPalette.HairlineDivider))
                TvSyncStripCell(
                    title = stringResource(R.string.login_count_movies),
                    count = progress.movieCount,
                    isActive = progress.stage == SyncStage.MOVIES,
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.width(1.dp).height(28.dp).background(SettingsPalette.HairlineDivider))
                TvSyncStripCell(
                    title = stringResource(R.string.login_count_series),
                    count = progress.seriesCount,
                    isActive = progress.stage == SyncStage.SERIES,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TvStageDotLabel(
    label: String,
    isDone: Boolean,
    isActive: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(
                    when {
                        isDone -> SettingsPalette.Success
                        isActive -> SettingsPalette.Accent
                        else -> SettingsPalette.TextMuted.copy(alpha = 0.35f)
                    }
                )
        )
        Text(
            text = label,
            color = when {
                isDone -> SettingsPalette.TextPrimary
                isActive -> SettingsPalette.Accent
                else -> SettingsPalette.TextMuted
            },
            fontSize = 11.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TvSyncStripCell(
    title: String,
    count: Int,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = String.format(Locale.getDefault(), "%,d", count),
            color = if (isActive) SettingsPalette.AccentBright else SettingsPalette.TextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )
        Text(
            text = title,
            color = if (isActive) SettingsPalette.Accent else SettingsPalette.TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
