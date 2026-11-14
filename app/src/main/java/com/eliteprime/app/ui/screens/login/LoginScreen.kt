package com.eliteprime.app.ui.screens.login

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import android.content.res.Configuration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import com.eliteprime.app.R
import com.eliteprime.app.pairing.ProviderQrPairingState
import com.google.firebase.crashlytics.FirebaseCrashlytics
import android.app.Activity
import android.content.pm.ActivityInfo
import com.eliteprime.app.ui.components.AppBackground
import com.eliteprime.app.ui.components.ArenaLiveLogo
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay

private val ArenaOrange = Color(0xFFFF6029)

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

    AppBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                if (isTv) {
                    TvLoginLayout(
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
                    MobileLoginLayout(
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
    }
}

@Composable
private fun TvLoginLayout(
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
    val isArabicLocale = (AppCompatDelegate.getApplicationLocales()[0]?.language ?: Locale.getDefault().language).equals("ar", ignoreCase = true)
    CompositionLocalProvider(LocalLayoutDirection provides if (isArabicLocale) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Surface(
            modifier = Modifier.widthIn(max = 940.dp),
            color = Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
        ) {
            Row(
                modifier = Modifier.padding(48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(64.dp)
            ) {
                // Manual Login Form
                Box(modifier = Modifier.weight(1.1f)) {
                    if (state is LoginState.Loading) {
                        SyncProgressView(syncProgress)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ArenaLiveLogo(textSize = 24.sp)
                                
                                Text(
                                    text = stringResource(R.string.login_title),
                                    color = ArenaOrange,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 18.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        
                        OutlinedTextField(
                            value = user,
                            onValueChange = onUserChange,
                            label = { Text(stringResource(R.string.login_username)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            colors = loginFieldColors()
                        )
                        
                        OutlinedTextField(
                            value = pass,
                            onValueChange = onPassChange,
                            label = { Text(stringResource(R.string.login_password)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            colors = loginFieldColors()
                        )
                        
                        Button(
                            onClick = onSubmit,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ArenaOrange)
                        ) {
                            Text(stringResource(R.string.login_btn), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }

                        // Store banner
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFFFF6029).copy(alpha = 0.08f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFFFF6029).copy(alpha = 0.25f))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .background(Color(0xFFFF6029).copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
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
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = stringResource(R.string.login_get_subscription),
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = 10.5.sp
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ArenaOrange,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Arena-lives.com",
                                            color = Color.White,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 12.sp,
                                            letterSpacing = 0.5.sp
                                        )
                                    }
                                }
                            }
                        }

                        if (state is LoginState.Error) {
                            ErrorBanner(state.message)
                        }
                    }
                }
            }

            // Separator
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(260.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.1f), Color.Transparent)
                        )
                    )
            )

            // RIGHT SIDE: QR Code
            Column(
                modifier = Modifier.weight(0.9f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                pairingState.qrBitmap?.let { bitmap ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White,
                        modifier = Modifier.size(200.dp)
                    ) {
                        Box(modifier = Modifier.padding(14.dp)) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "QR Code",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = stringResource(R.string.login_qr_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.login_qr_msg),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.5f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                    )
                    Text(
                        text = stringResource(R.string.login_qr_footer),
                        style = MaterialTheme.typography.labelSmall,
                        color = ArenaOrange.copy(alpha = 0.8f),
                        fontWeight = FontWeight.Bold
                    )
                } ?: run {
                    CircularProgressIndicator(color = ArenaOrange)
                    Text(stringResource(R.string.login_qr_generating), color = Color.White.copy(alpha = 0.5f), modifier = Modifier.padding(top = 16.dp))
                }
            }
        }
    }
    }
}

@Composable
private fun MobileLoginLayout(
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
    val uriHandler = LocalUriHandler.current

    val isArabicLocale = (AppCompatDelegate.getApplicationLocales()[0]?.language ?: Locale.getDefault().language).equals("ar", ignoreCase = true)
    CompositionLocalProvider(LocalLayoutDirection provides if (isArabicLocale) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isLandscape) 32.dp else 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .widthIn(max = if (isLandscape) 580.dp else 420.dp)
                    .verticalScroll(scrollState)
                    .imePadding()
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                ArenaLiveLogo(textSize = 28.sp)

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (state is LoginState.Loading) {
                            SyncProgressView(syncProgress)
                        } else {
                            // 1. Header: Centered Sign In
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.login_title),
                                    color = ArenaOrange,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 19.sp,
                                    letterSpacing = 0.5.sp,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.login_subtitle),
                                    color = Color.White.copy(alpha = 0.6f),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center
                                )
                            }

                            // 2. Input Fields: RTL text & labels
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                            tint = ArenaOrange.copy(alpha = 0.8f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    textStyle = LocalTextStyle.current.copy(
                                        textAlign = TextAlign.Start,
                                        textDirection = TextDirection.Content
                                    ),
                                    colors = loginFieldColors()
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
                                            tint = ArenaOrange.copy(alpha = 0.8f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = onTogglePasswordVisible) {
                                            Icon(
                                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = null,
                                                tint = Color.White.copy(alpha = 0.45f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    },
                                    textStyle = LocalTextStyle.current.copy(
                                        textAlign = TextAlign.Start,
                                        textDirection = TextDirection.Content
                                    ),
                                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    colors = loginFieldColors()
                                )
                            }

                            // 3. Centered Full-Width Login Button
                            Button(
                                onClick = onSubmit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ArenaOrange)
                            ) {
                                Text(
                                    text = stringResource(R.string.login_btn),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 16.sp,
                                    letterSpacing = 0.5.sp,
                                    color = Color.White
                                )
                            }

                            // 4. Dedicated Redesigned VPN Toggle Card
                            Surface(
                                onClick = { if (isByeDpiAvailable) onSecureToggle(!isSecureEnabled) },
                                color = if (isSecureEnabled && isByeDpiAvailable) ArenaOrange.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.05f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .alpha(if (isByeDpiAvailable) 1f else 0.5f),
                                border = BorderStroke(1.dp, if (isSecureEnabled && isByeDpiAvailable) ArenaOrange else Color.White.copy(alpha = 0.10f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .background(
                                                    if (isSecureEnabled && isByeDpiAvailable) ArenaOrange.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f),
                                                    RoundedCornerShape(8.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isSecureEnabled && isByeDpiAvailable) Icons.Default.Shield else Icons.Default.ShieldMoon,
                                                contentDescription = null,
                                                tint = if (isSecureEnabled && isByeDpiAvailable) ArenaOrange else Color.White.copy(alpha = 0.5f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = stringResource(R.string.login_vpn_title),
                                                color = Color.White,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = when {
                                                    !isByeDpiAvailable -> stringResource(R.string.login_vpn_unavailable)
                                                    isSecureEnabled -> stringResource(R.string.login_vpn_enabled)
                                                    else -> stringResource(R.string.login_vpn_disabled)
                                                },
                                                color = if (isSecureEnabled && isByeDpiAvailable) ArenaOrange else Color.White.copy(alpha = 0.5f),
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = isSecureEnabled && isByeDpiAvailable,
                                        onCheckedChange = null,
                                        enabled = isByeDpiAvailable,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = ArenaOrange,
                                            uncheckedThumbColor = Color.White.copy(alpha = 0.6f),
                                            uncheckedTrackColor = Color.White.copy(alpha = 0.15f),
                                            disabledCheckedTrackColor = ArenaOrange.copy(alpha = 0.5f),
                                            disabledUncheckedTrackColor = Color.White.copy(alpha = 0.05f)
                                        )
                                    )
                                }
                            }

                            // 5. Redesigned Store Card with Website Below
                            Surface(
                                onClick = {
                                    try {
                                        uriHandler.openUri("https://Arena-lives.com")
                                    } catch (_: Exception) {}
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFFFF6029).copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, Color(0xFFFF6029).copy(alpha = 0.25f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .background(Color(0xFFFF6029).copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ShoppingCart,
                                                contentDescription = null,
                                                tint = ArenaOrange,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.login_no_subscription),
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = stringResource(R.string.login_get_subscription),
                                                color = Color.White.copy(alpha = 0.65f),
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = ArenaOrange,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Arena-lives.com",
                                                color = Color.White,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 13.sp,
                                                letterSpacing = 0.5.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (state is LoginState.Error) {
                    Spacer(modifier = Modifier.height(16.dp))
                    ErrorBanner(state.message)
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun loginFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = ArenaOrange,
    unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
    focusedContainerColor = Color.White.copy(alpha = 0.05f),
    unfocusedContainerColor = Color.White.copy(alpha = 0.05f),
    cursorColor = ArenaOrange
)

@Composable
private fun ErrorBanner(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFFEF5350).copy(alpha = 0.12f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFEF5350), modifier = Modifier.size(18.dp))
            Text(text = text, color = Color(0xFFEF5350), fontSize = 13.sp, textAlign = TextAlign.Start)
        }
    }
}

@Composable
private fun SyncProgressView(progress: SyncProgress) {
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
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        // 1. Central Ring with Glowing Progress & Percentage
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(112.dp)
        ) {
            // Ambient Radial Glow
            Box(
                modifier = Modifier
                    .size(90.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(ArenaOrange.copy(alpha = 0.22f), Color.Transparent)
                        ),
                        CircleShape
                    )
            )

            // Background Track
            CircularProgressIndicator(
                progress = { 1f },
                color = Color.White.copy(alpha = 0.08f),
                strokeWidth = 6.dp,
                modifier = Modifier.fillMaxSize()
            )

            // Active Progress Ring
            CircularProgressIndicator(
                progress = { animatedProgress },
                color = ArenaOrange,
                strokeWidth = 6.dp,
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
                    fontSize = 22.sp,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = if (animatedProgress >= 1f) stringResource(R.string.sync_completed) else stringResource(R.string.sync_in_progress),
                    color = ArenaOrange,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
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
                fontSize = 13.5.sp,
                textAlign = TextAlign.Center
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccessTime,
                        contentDescription = null,
                        tint = ArenaOrange,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stringResource(R.string.sync_elapsed_time, formattedTime),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 3. Stage Stepper Bar (4 Stages: Categories, Live, Movies, Series)
        val stageChevron = if (LocalLayoutDirection.current == LayoutDirection.Rtl) {
            Icons.Default.ChevronLeft
        } else {
            Icons.Default.ChevronRight
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color.White.copy(alpha = 0.04f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.07f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SyncStagePill(stringResource(R.string.sync_stage_categories), progress.stage >= SyncStage.LIVE_CHANNELS, progress.stage == SyncStage.CATEGORIES)
                Icon(stageChevron, null, tint = Color.White.copy(alpha = 0.2f), modifier = Modifier.size(14.dp))
                SyncStagePill(stringResource(R.string.sync_stage_live), progress.stage >= SyncStage.MOVIES, progress.stage == SyncStage.LIVE_CHANNELS)
                Icon(stageChevron, null, tint = Color.White.copy(alpha = 0.2f), modifier = Modifier.size(14.dp))
                SyncStagePill(stringResource(R.string.sync_stage_movies), progress.stage >= SyncStage.SERIES, progress.stage == SyncStage.MOVIES)
                Icon(stageChevron, null, tint = Color.White.copy(alpha = 0.2f), modifier = Modifier.size(14.dp))
                SyncStagePill(stringResource(R.string.sync_stage_series), progress.stage >= SyncStage.FINALIZING, progress.stage == SyncStage.SERIES)
            }
        }

        // 4. Live Counters in 3 Sleek Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SyncCounterCard(
                title = stringResource(R.string.login_count_live),
                count = progress.liveCount,
                icon = Icons.Default.Tv,
                isActive = progress.stage == SyncStage.LIVE_CHANNELS,
                modifier = Modifier.weight(1f)
            )
            SyncCounterCard(
                title = stringResource(R.string.login_count_movies),
                count = progress.movieCount,
                icon = Icons.Default.Movie,
                isActive = progress.stage == SyncStage.MOVIES,
                modifier = Modifier.weight(1f)
            )
            SyncCounterCard(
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
private fun SyncStagePill(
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
                .size(7.dp)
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
                else -> Color.White.copy(alpha = 0.4f)
            },
            fontSize = 10.sp,
            fontWeight = if (isActive) FontWeight.Black else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SyncCounterCard(
    title: String,
    count: Int,
    icon: ImageVector,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = if (isActive) ArenaOrange.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            if (isActive) ArenaOrange.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.08f)
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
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
                fontSize = 15.sp
            )
            Text(
                text = title,
                color = if (isActive) ArenaOrange else Color.White.copy(alpha = 0.5f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
