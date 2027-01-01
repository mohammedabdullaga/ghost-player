package com.eliteprime.app.ui.screens.login

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.eliteprime.app.BuildConfig
import com.eliteprime.app.R
import com.eliteprime.app.pairing.ProviderQrPairingState
import com.eliteprime.app.pairing.ProviderQrPairingStatus
import com.eliteprime.app.ui.components.MeemLogo
import com.eliteprime.app.ui.screens.settings.SettingsCapsuleToggle
import com.eliteprime.app.ui.screens.settings.SettingsGroupCard
import com.eliteprime.app.ui.screens.settings.SettingsGroupRow
import com.eliteprime.app.ui.screens.settings.SettingsPalette
import com.eliteprime.app.ui.screens.settings.SettingsPillBadge
import com.eliteprime.app.ui.theme.LocalControlPlaneConfig
import com.eliteprime.app.util.isTelevisionDevice
import com.google.firebase.crashlytics.FirebaseCrashlytics
import java.util.Locale

@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onLoginSuccess: () -> Unit
) {
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val state by viewModel.loginState.collectAsState()
    val syncProgress by viewModel.syncProgress.collectAsState()
    val pairingState by viewModel.pairingState.collectAsState()
    val isSecureEnabled by viewModel.isSecureConnectionEnabled.collectAsState()
    val isByeDpiAvailable by viewModel.isByeDpiAvailable.collectAsState()

    val context = LocalContext.current
    val activity = context as? Activity
    val isTv = context.isTelevisionDevice()

    // Ensure mobile login screen is strictly locked to portrait mode by default
    DisposableEffect(isTv, activity) {
        if (!isTv && activity != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            viewModel.setPreferredOrientation("PORTRAIT")
        }
        onDispose { }
    }

    LaunchedEffect(state) {
        if (state is LoginState.Success) {
            FirebaseCrashlytics.getInstance().log("Login success - navigating to home/hub")
            onLoginSuccess()
        }
    }

    LaunchedEffect(isTv) {
        if (isTv) {
            viewModel.startQrPairing()
        }
    }

    val controlConfig = LocalControlPlaneConfig.current
    val loginBannerUrl = controlConfig.resolvedLoginBannerUrl()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SettingsPalette.CanvasBg)
    ) {
        // Subtle ambient top teal glow
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(340.dp)
                .background(
                    remember {
                        Brush.radialGradient(
                            colors = listOf(
                                SettingsPalette.Accent.copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        )
                    }
                )
        )

        if (loginBannerUrl != null) {
            AsyncImage(
                model = loginBannerUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.16f)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                SettingsPalette.CanvasBg.copy(alpha = 0.65f),
                                SettingsPalette.CanvasBg.copy(alpha = 0.94f)
                            )
                        )
                    )
            )
        }

        if (isTv) {
            TvFallbackLoginLayout(
                state = state,
                syncProgress = syncProgress,
                pairingState = pairingState,
                user = user,
                onUserChange = { user = it },
                pass = pass,
                onPassChange = { pass = it },
                passwordVisible = passwordVisible,
                onTogglePasswordVisible = { passwordVisible = !passwordVisible },
                isSecureEnabled = isSecureEnabled,
                isByeDpiAvailable = isByeDpiAvailable,
                onSecureToggle = { viewModel.setSecureConnectionEnabled(it) },
                onSubmit = { viewModel.login(user, pass) }
            )
        } else {
            MobileEditorialLoginLayout(
                state = state,
                syncProgress = syncProgress,
                user = user,
                onUserChange = { user = it },
                pass = pass,
                onPassChange = { pass = it },
                passwordVisible = passwordVisible,
                onTogglePasswordVisible = { passwordVisible = !passwordVisible },
                isSecureEnabled = isSecureEnabled,
                isByeDpiAvailable = isByeDpiAvailable,
                onSecureToggle = { viewModel.setSecureConnectionEnabled(it) },
                onSubmit = { viewModel.login(user, pass) }
            )
        }
    }
}

@Composable
private fun TvFallbackLoginLayout(
    state: LoginState,
    syncProgress: SyncProgress,
    pairingState: ProviderQrPairingState,
    user: String,
    onUserChange: (String) -> Unit,
    pass: String,
    onPassChange: (String) -> Unit,
    passwordVisible: Boolean,
    onTogglePasswordVisible: () -> Unit,
    isSecureEnabled: Boolean,
    isByeDpiAvailable: Boolean,
    onSecureToggle: (Boolean) -> Unit,
    onSubmit: () -> Unit
) {
    val isArabicLocale = (AppCompatDelegate.getApplicationLocales()[0]?.language ?: Locale.getDefault().language)
        .equals("ar", ignoreCase = true)

    CompositionLocalProvider(LocalLayoutDirection provides if (isArabicLocale) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Row(modifier = Modifier.fillMaxSize()) {
            // Left Form Stage
            Box(
                modifier = Modifier
                    .weight(0.56f)
                    .fillMaxHeight()
                    .padding(horizontal = 48.dp, vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                if (state is LoginState.Loading) {
                    EditorialSyncProgressView(
                        progress = syncProgress,
                        modifier = Modifier.widthIn(max = 460.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier.widthIn(max = 440.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        MeemLogo(
                            height = 40.dp,
                            maxWidth = 192.dp
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.login_title),
                                color = SettingsPalette.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 26.sp
                            )
                            Text(
                                text = stringResource(R.string.login_subtitle),
                                color = SettingsPalette.TextSecondary,
                                fontSize = 13.sp
                            )
                        }

                        OutlinedTextField(
                            value = user,
                            onValueChange = onUserChange,
                            label = { Text(stringResource(R.string.login_username)) },
                            leadingIcon = {
                                Icon(Icons.Default.Person, null, tint = SettingsPalette.TextMuted, modifier = Modifier.size(19.dp))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = editorialLoginFieldColors()
                        )

                        OutlinedTextField(
                            value = pass,
                            onValueChange = onPassChange,
                            label = { Text(stringResource(R.string.login_password)) },
                            leadingIcon = {
                                Icon(Icons.Default.Lock, null, tint = SettingsPalette.TextMuted, modifier = Modifier.size(19.dp))
                            },
                            trailingIcon = {
                                IconButton(onClick = onTogglePasswordVisible) {
                                    Icon(
                                        if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null,
                                        tint = SettingsPalette.TextMuted
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            colors = editorialLoginFieldColors()
                        )

                        Button(
                            onClick = onSubmit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SettingsPalette.Accent,
                                contentColor = SettingsPalette.InkOnAccent
                            )
                        ) {
                            Text(stringResource(R.string.login_btn), fontWeight = FontWeight.Bold, fontSize = 15.5.sp)
                        }

                        SettingsGroupCard(cornerRadius = 16.dp) {
                            SettingsGroupRow(
                                title = stringResource(R.string.login_vpn_title),
                                subtitle = when {
                                    !isByeDpiAvailable -> stringResource(R.string.login_vpn_unavailable)
                                    isSecureEnabled -> stringResource(R.string.login_vpn_enabled)
                                    else -> stringResource(R.string.login_vpn_disabled)
                                },
                                icon = if (isSecureEnabled && isByeDpiAvailable) Icons.Default.Shield else Icons.Default.ShieldMoon,
                                enabled = isByeDpiAvailable,
                                isTv = false,
                                onClick = { if (isByeDpiAvailable) onSecureToggle(!isSecureEnabled) },
                                trailing = {
                                    SettingsCapsuleToggle(
                                        checked = isSecureEnabled && isByeDpiAvailable,
                                        enabled = isByeDpiAvailable
                                    )
                                }
                            )
                        }

                        if (state is LoginState.Error) {
                            EditorialErrorBanner(state.message)
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(SettingsPalette.Hairline)
            )

            // Right Obsidian QR Stage
            Box(
                modifier = Modifier
                    .weight(0.44f)
                    .fillMaxHeight()
                    .background(SettingsPalette.RailBg),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.padding(32.dp),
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

                    Spacer(Modifier.height(20.dp))

                    pairingState.qrBitmap?.let { bitmap ->
                        Box(
                            modifier = Modifier
                                .size(204.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(SettingsPalette.GroupBg)
                                .border(1.dp, SettingsPalette.AccentBorder, RoundedCornerShape(24.dp))
                                .padding(10.dp)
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

                        Spacer(Modifier.height(18.dp))

                        Text(
                            text = stringResource(R.string.login_qr_msg),
                            color = SettingsPalette.TextSecondary,
                            textAlign = TextAlign.Center,
                            fontSize = 12.5.sp,
                            modifier = Modifier.widthIn(max = 260.dp)
                        )

                        Spacer(Modifier.height(12.dp))

                        Text(
                            text = stringResource(R.string.login_qr_footer),
                            color = SettingsPalette.Accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } ?: run {
                        CircularProgressIndicator(color = SettingsPalette.Accent)
                        Spacer(Modifier.height(14.dp))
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

@Composable
private fun MobileEditorialLoginLayout(
    state: LoginState,
    syncProgress: SyncProgress,
    user: String,
    onUserChange: (String) -> Unit,
    pass: String,
    onPassChange: (String) -> Unit,
    passwordVisible: Boolean,
    onTogglePasswordVisible: () -> Unit,
    isSecureEnabled: Boolean,
    isByeDpiAvailable: Boolean,
    onSecureToggle: (Boolean) -> Unit,
    onSubmit: () -> Unit
) {
    val scrollState = rememberScrollState()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val isArabicLocale = (AppCompatDelegate.getApplicationLocales()[0]?.language ?: Locale.getDefault().language)
        .equals("ar", ignoreCase = true)

    CompositionLocalProvider(LocalLayoutDirection provides if (isArabicLocale) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = if (isLandscape) 32.dp else 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = if (isLandscape) 520.dp else 420.dp)
                    .verticalScroll(scrollState)
                    .imePadding()
                    .padding(vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Top Brand Bar (directly on dark editorial canvas)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MeemLogo(
                        height = 38.dp,
                        maxWidth = 188.dp
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        color = SettingsPalette.TextMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (state is LoginState.Loading) {
                    SettingsGroupCard(cornerRadius = 22.dp) {
                        Box(modifier = Modifier.padding(22.dp)) {
                            EditorialSyncProgressView(progress = syncProgress)
                        }
                    }
                } else {
                    // Editorial Headline & Subtitle
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.login_title),
                            color = SettingsPalette.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 26.sp,
                            letterSpacing = (-0.4).sp
                        )
                        Text(
                            text = stringResource(R.string.login_subtitle),
                            color = SettingsPalette.TextSecondary,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp
                        )
                    }

                    // Primary Credentials Card
                    SettingsGroupCard(cornerRadius = 22.dp) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            OutlinedTextField(
                                value = user,
                                onValueChange = onUserChange,
                                label = { Text(stringResource(R.string.login_username), fontSize = 13.sp) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = SettingsPalette.Accent,
                                        modifier = Modifier.size(19.dp)
                                    )
                                },
                                textStyle = LocalTextStyle.current.copy(
                                    fontSize = 15.sp,
                                    textAlign = TextAlign.Start,
                                    textDirection = TextDirection.Content
                                ),
                                colors = editorialLoginFieldColors()
                            )

                            OutlinedTextField(
                                value = pass,
                                onValueChange = onPassChange,
                                label = { Text(stringResource(R.string.login_password), fontSize = 13.sp) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = SettingsPalette.Accent,
                                        modifier = Modifier.size(19.dp)
                                    )
                                },
                                trailingIcon = {
                                    IconButton(onClick = onTogglePasswordVisible) {
                                        Icon(
                                            imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = null,
                                            tint = SettingsPalette.TextMuted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                },
                                textStyle = LocalTextStyle.current.copy(
                                    fontSize = 15.sp,
                                    textAlign = TextAlign.Start,
                                    textDirection = TextDirection.Content
                                ),
                                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                colors = editorialLoginFieldColors()
                            )

                            Spacer(Modifier.height(2.dp))

                            Button(
                                onClick = onSubmit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SettingsPalette.Accent,
                                    contentColor = SettingsPalette.InkOnAccent
                                )
                            ) {
                                Text(
                                    text = stringResource(R.string.login_btn),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.5.sp
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    // Error Banner
                    if (state is LoginState.Error) {
                        EditorialErrorBanner(state.message)
                    }

                    // Secure Connection / VPN Toggle Card (Capsule Switch)
                    SettingsGroupCard(
                        cornerRadius = 18.dp,
                        borderColor = if (isSecureEnabled && isByeDpiAvailable) SettingsPalette.AccentBorder else SettingsPalette.Hairline
                    ) {
                        SettingsGroupRow(
                            title = stringResource(R.string.login_vpn_title),
                            subtitle = when {
                                !isByeDpiAvailable -> stringResource(R.string.login_vpn_unavailable)
                                isSecureEnabled -> stringResource(R.string.login_vpn_enabled)
                                else -> stringResource(R.string.login_vpn_disabled)
                            },
                            icon = if (isSecureEnabled && isByeDpiAvailable) Icons.Default.Shield else Icons.Default.ShieldMoon,
                            iconTint = if (isSecureEnabled && isByeDpiAvailable) SettingsPalette.Accent else SettingsPalette.TextMuted,
                            enabled = isByeDpiAvailable,
                            isTv = false,
                            onClick = { if (isByeDpiAvailable) onSecureToggle(!isSecureEnabled) },
                            trailing = {
                                SettingsCapsuleToggle(
                                    checked = isSecureEnabled && isByeDpiAvailable,
                                    enabled = isByeDpiAvailable
                                )
                            }
                        )
                    }

                    // Quiet Subscription Notice Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = SettingsPalette.RailBg.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, SettingsPalette.Hairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SettingsPalette.AccentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = SettingsPalette.Accent,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.login_no_subscription),
                                    color = SettingsPalette.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = stringResource(R.string.login_get_subscription),
                                    color = SettingsPalette.TextMuted,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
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
private fun editorialLoginFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = SettingsPalette.TextPrimary,
    unfocusedTextColor = SettingsPalette.TextPrimary,
    focusedBorderColor = SettingsPalette.Accent,
    unfocusedBorderColor = SettingsPalette.Hairline,
    focusedContainerColor = SettingsPalette.SegmentedTrack,
    unfocusedContainerColor = SettingsPalette.SegmentedTrack,
    focusedLabelColor = SettingsPalette.Accent,
    unfocusedLabelColor = SettingsPalette.TextMuted,
    cursorColor = SettingsPalette.Accent
)

@Composable
private fun EditorialErrorBanner(text: String) {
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
private fun EditorialSyncProgressView(
    progress: SyncProgress,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.progressPercent.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "syncProgressAnimation"
    )
    val minutes = progress.elapsedSeconds / 60
    val seconds = progress.elapsedSeconds % 60
    val formattedTime = String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(116.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(90.dp)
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
                    fontSize = 23.sp
                )
                Text(
                    text = if (animatedProgress >= 1f) {
                        stringResource(R.string.sync_completed)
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
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
            SettingsPillBadge(
                text = stringResource(R.string.sync_elapsed_time, formattedTime),
                textColor = SettingsPalette.TextSecondary,
                containerColor = SettingsPalette.SegmentedTrack,
                borderColor = SettingsPalette.Hairline,
                dotColor = SettingsPalette.Accent
            )
        }

        val stageChevron = if (LocalLayoutDirection.current == LayoutDirection.Rtl) {
            Icons.Default.ChevronLeft
        } else {
            Icons.Default.ChevronRight
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = SettingsPalette.SegmentedTrack,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, SettingsPalette.Hairline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MobileStageDotLabel(stringResource(R.string.sync_stage_categories), progress.stage >= SyncStage.LIVE_CHANNELS, progress.stage == SyncStage.CATEGORIES)
                Icon(stageChevron, null, tint = SettingsPalette.TextMuted.copy(alpha = 0.4f), modifier = Modifier.size(13.dp))
                MobileStageDotLabel(stringResource(R.string.sync_stage_live), progress.stage >= SyncStage.MOVIES, progress.stage == SyncStage.LIVE_CHANNELS)
                Icon(stageChevron, null, tint = SettingsPalette.TextMuted.copy(alpha = 0.4f), modifier = Modifier.size(13.dp))
                MobileStageDotLabel(stringResource(R.string.sync_stage_movies), progress.stage >= SyncStage.SERIES, progress.stage == SyncStage.MOVIES)
                Icon(stageChevron, null, tint = SettingsPalette.TextMuted.copy(alpha = 0.4f), modifier = Modifier.size(13.dp))
                MobileStageDotLabel(stringResource(R.string.sync_stage_series), progress.stage >= SyncStage.FINALIZING, progress.stage == SyncStage.SERIES)
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = SettingsPalette.SegmentedTrack,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, SettingsPalette.Hairline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MobileSyncStripCell(
                    title = stringResource(R.string.login_count_live),
                    count = progress.liveCount,
                    isActive = progress.stage == SyncStage.LIVE_CHANNELS,
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.width(1.dp).height(26.dp).background(SettingsPalette.HairlineDivider))
                MobileSyncStripCell(
                    title = stringResource(R.string.login_count_movies),
                    count = progress.movieCount,
                    isActive = progress.stage == SyncStage.MOVIES,
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.width(1.dp).height(26.dp).background(SettingsPalette.HairlineDivider))
                MobileSyncStripCell(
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
private fun MobileStageDotLabel(
    label: String,
    isDone: Boolean,
    isActive: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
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
            fontSize = 10.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MobileSyncStripCell(
    title: String,
    count: Int,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = String.format(Locale.getDefault(), "%,d", count),
            color = if (isActive) SettingsPalette.AccentBright else SettingsPalette.TextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )
        Text(
            text = title,
            color = if (isActive) SettingsPalette.Accent else SettingsPalette.TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
