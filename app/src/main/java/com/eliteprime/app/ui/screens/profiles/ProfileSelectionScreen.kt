package com.eliteprime.app.ui.screens.profiles

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.eliteprime.app.R
import com.eliteprime.app.data.repository.ProfileRepository
import com.eliteprime.app.domain.model.BrandThemeConfig
import com.eliteprime.app.domain.model.ProfileAvatarPresets
import com.eliteprime.app.domain.model.UserProfile
import com.eliteprime.app.ui.components.AppBackground
import com.eliteprime.app.ui.components.MeemLogo
import com.eliteprime.app.ui.components.MeemLogoVariant
import com.eliteprime.app.ui.theme.LocalBrandConfig
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.theme.LocalBrandStyle
import com.eliteprime.app.util.isTelevisionDevice
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import javax.inject.Inject

@HiltViewModel
class ProfilesViewModel @Inject constructor(
    private val profileRepository: ProfileRepository
) : ViewModel() {
    val profiles = profileRepository.profiles
    val activeProfile = profileRepository.activeProfile
    val askProfileOnLaunch = profileRepository.askProfileOnLaunch

    fun selectProfile(profileId: String) {
        profileRepository.selectProfile(profileId)
    }

    fun setAskOnLaunch(enabled: Boolean) {
        profileRepository.setAskProfileOnLaunch(enabled)
    }

    fun createProfile(
        name: String,
        avatarKey: String,
        avatarColorHex: String,
        isKids: Boolean,
        rawPin: String?,
        themePreset: String?
    ) {
        profileRepository.createProfile(
            name = name,
            avatarKey = avatarKey,
            avatarColorHex = avatarColorHex,
            isKids = isKids,
            rawPin = rawPin,
            themePreset = themePreset
        )
    }

    fun updateProfile(
        profileId: String,
        name: String,
        avatarKey: String,
        avatarColorHex: String,
        isKids: Boolean,
        newRawPin: String?,
        clearPin: Boolean,
        themePreset: String?
    ) {
        profileRepository.updateProfile(
            profileId = profileId,
            name = name,
            avatarKey = avatarKey,
            avatarColorHex = avatarColorHex,
            isKids = isKids,
            newRawPin = newRawPin,
            clearPin = clearPin,
            themePreset = themePreset
        )
    }

    fun deleteProfile(profileId: String) {
        profileRepository.deleteProfile(profileId)
    }
}

fun profileAvatarIcon(avatarKey: String): ImageVector = when (avatarKey.trim().lowercase()) {
    ProfileAvatarPresets.AVATAR_KIDS,
    ProfileAvatarPresets.AVATAR_KIDS_DEFAULT,
    "kid_1" -> Icons.Rounded.ChildCare
    ProfileAvatarPresets.AVATAR_CROWN -> Icons.Rounded.Star
    ProfileAvatarPresets.AVATAR_SPORTS -> Icons.Rounded.SportsSoccer
    ProfileAvatarPresets.AVATAR_ROCKET -> Icons.Rounded.RocketLaunch
    ProfileAvatarPresets.AVATAR_GAMEPAD -> Icons.Rounded.SportsEsports
    ProfileAvatarPresets.AVATAR_MUSIC -> Icons.Rounded.MusicNote
    ProfileAvatarPresets.AVATAR_SPARKLE -> Icons.Rounded.AutoAwesome
    else -> Icons.Rounded.Movie
}

fun parseProfileColor(hex: String, fallback: Color = Color(0xFF3B82F6)): Color {
    return runCatching {
        val cleaned = hex.trim().removePrefix("#")
        if (cleaned.length == 6) {
            Color(0xFF000000L or cleaned.toLong(16))
        } else {
            fallback
        }
    }.getOrDefault(fallback)
}

@Composable
fun ProfileAvatarBadge(
    profile: UserProfile,
    size: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    val brandConfig = LocalBrandConfig.current
    val resolvedAvatarUrl = remember(brandConfig, profile.avatarKey, profile.isKids) {
        brandConfig.resolveProfileAvatar(profile.avatarKey, profile.isKids)?.resolvedImageUrl()
    }
    val baseColor = parseProfileColor(profile.avatarColorHex)
    val shape = RoundedCornerShape((size.value * 0.30f).dp)
    val context = LocalContext.current
    var imageFailed by remember(resolvedAvatarUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                if (resolvedAvatarUrl != null && !imageFailed) {
                    Brush.linearGradient(listOf(Color(0xFF0A0D16), Color(0xFF101524)))
                } else {
                    Brush.linearGradient(
                        listOf(
                            baseColor.copy(alpha = 0.95f),
                            baseColor.copy(alpha = 0.55f)
                        )
                    )
                }
            )
            .border(1.dp, Color.White.copy(alpha = 0.28f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (resolvedAvatarUrl != null && !imageFailed) {
            AsyncImage(
                model = remember(resolvedAvatarUrl) {
                    ImageRequest.Builder(context)
                        .data(resolvedAvatarUrl)
                        .crossfade(true)
                        .build()
                },
                contentDescription = profile.name,
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = profileAvatarIcon(profile.avatarKey),
                contentDescription = profile.name,
                tint = Color.White,
                modifier = Modifier.size((size.value * 0.58f).dp)
            )
        }
    }
}

/**
 * Compact profile pill for Home topbar / Velvet Rose navbar / TV rail / Settings.
 */
@Composable
fun ProfileAvatarChip(
    profile: UserProfile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val palette = LocalBrandPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "profileChipScale"
    )

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                if (isFocused) palette.primary.copy(alpha = 0.22f)
                else palette.surfaceElevated.copy(alpha = 0.85f)
            )
            .border(
                width = if (isFocused) 1.8.dp else 1.dp,
                color = if (isFocused) palette.primary else palette.divider,
                shape = CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(
                start = 4.dp,
                end = if (compact) 4.dp else 10.dp,
                top = 4.dp,
                bottom = 4.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        ProfileAvatarBadge(profile = profile, size = if (compact) 28.dp else 26.dp)
        if (!compact) {
            Text(
                text = profile.name,
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 88.dp)
            )
            if (profile.isKids) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFFF59E0B))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = stringResource(R.string.profiles_kids_badge),
                        color = Color(0xFF1A1002),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSelectionScreen(
    onProfileSelected: (UserProfile) -> Unit,
    onDismiss: (() -> Unit)? = null,
    viewModel: ProfilesViewModel = hiltViewModel()
) {
    val profiles by viewModel.profiles.collectAsState()
    val activeProfile by viewModel.activeProfile.collectAsState()
    val askOnLaunch by viewModel.askProfileOnLaunch.collectAsState()
    val palette = LocalBrandPalette.current
    val brandConfig = LocalBrandConfig.current
    val isTv = LocalContext.current.isTelevisionDevice()

    var isManageMode by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<UserProfile?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var pinPromptProfile by remember { mutableStateOf<UserProfile?>(null) }
    var pinTargetIsEdit by remember { mutableStateOf(false) }

    val firstProfileFocusRequester = remember { FocusRequester() }

    LaunchedEffect(profiles.size, isTv) {
        if (isTv && profiles.isNotEmpty()) {
            delay(80)
            runCatching { firstProfileFocusRequester.requestFocus() }
        }
    }

    BackHandler(enabled = onDismiss != null || isManageMode) {
        when {
            isManageMode -> isManageMode = false
            onDismiss != null -> onDismiss()
        }
    }

    val handleProfileClick: (UserProfile) -> Unit = { profile ->
        if (isManageMode) {
            if (profile.hasPin()) {
                pinTargetIsEdit = true
                pinPromptProfile = profile
            } else {
                editingProfile = profile
            }
        } else {
            if (profile.hasPin()) {
                pinTargetIsEdit = false
                pinPromptProfile = profile
            } else {
                viewModel.selectProfile(profile.id)
                onProfileSelected(profile)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AppBackground(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isTv) 56.dp else 22.dp, vertical = if (isTv) 42.dp else 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Centered brand wordmark above "Who's Watching"
                MeemLogo(
                    height = if (isTv) 46.dp else 38.dp,
                    maxWidth = if (isTv) 220.dp else 180.dp,
                    variant = MeemLogoVariant.WORDMARK,
                    brandConfigOverride = brandConfig
                )
                Spacer(modifier = Modifier.height(if (isTv) 18.dp else 14.dp))

                Text(
                    text = if (isManageMode) {
                        stringResource(R.string.profiles_manage)
                    } else {
                        stringResource(R.string.profiles_whos_watching)
                    },
                    color = palette.textPrimary,
                    fontSize = if (isTv) 34.sp else 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.profiles_subtitle),
                    color = palette.textSecondary,
                    fontSize = if (isTv) 15.sp else 13.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(if (isTv) 36.dp else 28.dp))

                // Netflix-style profile cards row/grid
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 26.dp else 18.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(if (isTv) 22.dp else 18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    profiles.forEachIndexed { index, profile ->
                        ProfileTileCard(
                            profile = profile,
                            isActive = profile.id == activeProfile.id,
                            isManageMode = isManageMode,
                            isTv = isTv,
                            onClick = { handleProfileClick(profile) },
                            modifier = if (index == 0) Modifier.focusRequester(firstProfileFocusRequester) else Modifier
                        )
                    }

                    if (profiles.size < UserProfile.MAX_PROFILES) {
                        AddProfileTileCard(
                            isTv = isTv,
                            onClick = { isCreatingNew = true }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (isTv) 38.dp else 30.dp))

                // Bottom action strip
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ProfileActionPill(
                        label = if (isManageMode) {
                            stringResource(R.string.profiles_done)
                        } else {
                            stringResource(R.string.profiles_manage)
                        },
                        icon = if (isManageMode) Icons.Rounded.Check else Icons.Rounded.Edit,
                        highlighted = isManageMode,
                        onClick = { isManageMode = !isManageMode }
                    )

                    ProfileActionPill(
                        label = "${stringResource(R.string.profiles_ask_on_startup)}: ${if (askOnLaunch) "ON" else "OFF"}",
                        icon = null,
                        highlighted = askOnLaunch,
                        onClick = { viewModel.setAskOnLaunch(!askOnLaunch) }
                    )

                    if (onDismiss != null) {
                        ProfileActionPill(
                            label = stringResource(R.string.profiles_cancel),
                            icon = Icons.Rounded.Close,
                            highlighted = false,
                            onClick = onDismiss
                        )
                    }
                }
            }
        }
    }

    // 4-Digit PIN Verification Dialog (TV D-pad keypad + Mobile touch)
    val pendingPinProfile = pinPromptProfile
    if (pendingPinProfile != null) {
        ProfilePinDialog(
            profile = pendingPinProfile,
            onDismiss = { pinPromptProfile = null },
            onPinVerified = {
                pinPromptProfile = null
                if (pinTargetIsEdit) {
                    editingProfile = pendingPinProfile
                } else {
                    viewModel.selectProfile(pendingPinProfile.id)
                    onProfileSelected(pendingPinProfile)
                }
            }
        )
    }

    // Create / Edit Profile Dialog
    if (isCreatingNew || editingProfile != null) {
        ProfileEditorDialog(
            existing = editingProfile,
            canDelete = editingProfile != null && !editingProfile!!.isDefaultMain() && profiles.size > 1,
            onDismiss = {
                isCreatingNew = false
                editingProfile = null
            },
            onSave = { name, avatarKey, colorHex, isKids, rawPin, clearPin, themePreset ->
                val target = editingProfile
                if (target == null) {
                    viewModel.createProfile(
                        name = name,
                        avatarKey = avatarKey,
                        avatarColorHex = colorHex,
                        isKids = isKids,
                        rawPin = rawPin,
                        themePreset = themePreset
                    )
                } else {
                    viewModel.updateProfile(
                        profileId = target.id,
                        name = name,
                        avatarKey = avatarKey,
                        avatarColorHex = colorHex,
                        isKids = isKids,
                        newRawPin = rawPin,
                        clearPin = clearPin,
                        themePreset = themePreset
                    )
                }
                isCreatingNew = false
                editingProfile = null
            },
            onDelete = {
                editingProfile?.let { viewModel.deleteProfile(it.id) }
                editingProfile = null
            }
        )
    }
}

@Composable
private fun ProfileTileCard(
    profile: UserProfile,
    isActive: Boolean,
    isManageMode: Boolean,
    isTv: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val brandConfig = LocalBrandConfig.current
    val context = LocalContext.current
    val resolvedAvatarUrl = remember(brandConfig, profile.avatarKey, profile.isKids) {
        brandConfig.resolveProfileAvatar(profile.avatarKey, profile.isKids)?.resolvedImageUrl()
    }
    var imageFailed by remember(resolvedAvatarUrl) { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.09f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "profileTileScale"
    )
    val tileSize = if (isTv) 128.dp else 98.dp
    val baseColor = parseProfileColor(profile.avatarColorHex)
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            isActive -> palette.primary
            else -> Color.White.copy(alpha = 0.16f)
        },
        label = "profileTileBorder"
    )
    val tileShape = RoundedCornerShape(if (isTv) 26.dp else 22.dp)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .width(tileSize + 14.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .size(tileSize)
                .clip(tileShape)
                .background(
                    if (resolvedAvatarUrl != null && !imageFailed) {
                        Brush.linearGradient(listOf(Color(0xFF0A0D16), Color(0xFF101524)))
                    } else {
                        Brush.linearGradient(
                            listOf(
                                baseColor.copy(alpha = 0.95f),
                                baseColor.copy(alpha = 0.45f)
                            )
                        )
                    }
                )
                .border(
                    width = if (isFocused) 3.dp else if (isActive) 2.dp else 1.dp,
                    color = borderColor,
                    shape = tileShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (resolvedAvatarUrl != null && !imageFailed) {
                AsyncImage(
                    model = remember(resolvedAvatarUrl) {
                        ImageRequest.Builder(context)
                            .data(resolvedAvatarUrl)
                            .crossfade(true)
                            .build()
                    },
                    contentDescription = profile.name,
                    contentScale = ContentScale.Crop,
                    onError = { imageFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = profileAvatarIcon(profile.avatarKey),
                    contentDescription = profile.name,
                    tint = Color.White,
                    modifier = Modifier.size(if (isTv) 54.dp else 42.dp)
                )
            }

            // Kids badge
            if (profile.isKids) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF59E0B))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.profiles_kids_badge),
                        color = Color(0xFF1A1002),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // PIN lock indicator
            if (profile.hasPin()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            // Manage mode overlay
            if (isManageMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(palette.primary)
                            .border(2.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = palette.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = profile.name,
                color = if (isFocused) Color.White else palette.textPrimary,
                fontSize = if (isTv) 16.sp else 14.sp,
                fontWeight = if (isFocused || isActive) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val themeLabel = profileThemeLabel(profile.themePreset)
            if (themeLabel != null) {
                Text(
                    text = themeLabel,
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AddProfileTileCard(
    isTv: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "addProfileTileScale"
    )
    val tileSize = if (isTv) 128.dp else 98.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .width(tileSize + 14.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .size(tileSize)
                .clip(RoundedCornerShape(if (isTv) 26.dp else 22.dp))
                .background(
                    if (isFocused) palette.primary.copy(alpha = 0.2f)
                    else palette.surfaceElevated.copy(alpha = 0.65f)
                )
                .border(
                    width = if (isFocused) 2.5.dp else 1.2.dp,
                    color = if (isFocused) palette.primary else palette.divider,
                    shape = RoundedCornerShape(if (isTv) 26.dp else 22.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.profiles_add),
                tint = if (isFocused) palette.primary else palette.textSecondary,
                modifier = Modifier.size(if (isTv) 48.dp else 38.dp)
            )
        }
        Text(
            text = stringResource(R.string.profiles_add),
            color = if (isFocused) palette.primary else palette.textSecondary,
            fontSize = if (isTv) 15.sp else 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun ProfileActionPill(
    label: String,
    icon: ImageVector?,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val style = LocalBrandStyle.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    Row(
        modifier = Modifier
            .clip(style.buttonShape)
            .background(
                when {
                    isFocused -> palette.primary
                    highlighted -> palette.primary.copy(alpha = 0.2f)
                    else -> palette.surfaceElevated.copy(alpha = 0.8f)
                }
            )
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused || highlighted) palette.primary else palette.divider,
                shape = style.buttonShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isFocused) palette.onPrimary else palette.textPrimary,
                modifier = Modifier.size(17.dp)
            )
        }
        Text(
            text = label,
            color = if (isFocused) palette.onPrimary else palette.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun profileThemeLabel(preset: String?): String? = when (preset?.trim()?.lowercase()) {
    BrandThemeConfig.PRESET_MEEM_CLASSIC -> "MeeM Classic"
    BrandThemeConfig.PRESET_MIDNIGHT_NAVY -> "Midnight Cinema"
    BrandThemeConfig.PRESET_VELVET_ROSE -> "Velvet Rose"
    BrandThemeConfig.PRESET_CUSTOM -> stringResource(R.string.theme_custom_title)
    else -> null
}

@Composable
private fun ProfilePinDialog(
    profile: UserProfile,
    onDismiss: () -> Unit,
    onPinVerified: () -> Unit
) {
    val palette = LocalBrandPalette.current
    var entered by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val wrongPinText = stringResource(R.string.profiles_pin_wrong)

    fun appendDigit(d: String) {
        if (entered.length >= 4) return
        errorMsg = null
        val next = entered + d
        entered = next
        if (next.length == 4) {
            if (profile.verifyPin(next)) {
                onPinVerified()
            } else {
                errorMsg = wrongPinText
                entered = ""
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, palette.divider),
            modifier = Modifier
                .widthIn(min = 300.dp, max = 380.dp)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ProfileAvatarBadge(profile = profile, size = 48.dp)
                Text(
                    text = stringResource(R.string.profiles_pin_prompt_title, profile.name),
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                // 4 PIN dots
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(4) { idx ->
                        val filled = idx < entered.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (filled) palette.primary else Color.Transparent)
                                .border(2.dp, if (filled) palette.primary else palette.textSecondary, CircleShape)
                        )
                    }
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        color = Color(0xFFEF4444),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // D-pad & touch friendly 3x4 keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("C", "0", "DEL")
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { key ->
                                PinPadKey(
                                    label = key,
                                    onClick = {
                                        when (key) {
                                            "C" -> {
                                                entered = ""
                                                errorMsg = null
                                            }
                                            "DEL" -> {
                                                if (entered.isNotEmpty()) entered = entered.dropLast(1)
                                            }
                                            else -> appendDigit(key)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.profiles_cancel), color = palette.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun PinPadKey(
    label: String,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    Box(
        modifier = Modifier
            .size(width = 74.dp, height = 50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isFocused) palette.primary else palette.surfaceElevated)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Color.White else palette.divider,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (label == "DEL") {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                contentDescription = "Backspace",
                tint = if (isFocused) palette.onPrimary else palette.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        } else {
            Text(
                text = label,
                color = if (isFocused) palette.onPrimary else palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileEditorDialog(
    existing: UserProfile?,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        avatarKey: String,
        colorHex: String,
        isKids: Boolean,
        rawPin: String?,
        clearPin: Boolean,
        themePreset: String?
    ) -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val brandConfig = LocalBrandConfig.current
    val context = LocalContext.current
    val remoteAvatars = remember(brandConfig) { brandConfig.enabledProfileAvatars() }
    val defaultMainAvatarKey = remember(brandConfig) {
        brandConfig.defaultMainAvatar()?.normalizedKey() ?: ProfileAvatarPresets.AVATAR_MAIN_DEFAULT
    }
    val defaultKidsAvatarKey = remember(brandConfig) {
        brandConfig.defaultKidsAvatar()?.normalizedKey() ?: ProfileAvatarPresets.AVATAR_KIDS_DEFAULT
    }

    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var isKids by remember(existing?.id) { mutableStateOf(existing?.isKids ?: false) }
    var avatarKey by remember(existing?.id, remoteAvatars) {
        val initial = if (existing == null) {
            defaultMainAvatarKey
        } else {
            val resolved = brandConfig.resolveProfileAvatar(existing.avatarKey, existing.isKids)
            resolved?.normalizedKey() ?: existing.avatarKey
        }
        mutableStateOf(initial)
    }
    var colorHex by remember(existing?.id) {
        mutableStateOf(existing?.avatarColorHex ?: ProfileAvatarPresets.ACCENT_COLORS.first())
    }
    var themePreset by remember(existing?.id) { mutableStateOf(existing?.themePreset) }
    var rawPin by remember(existing?.id) { mutableStateOf("") }
    var clearPin by remember(existing?.id) { mutableStateOf(false) }

    val themeOptions = listOf(
        null to stringResource(R.string.profiles_theme_default),
        BrandThemeConfig.PRESET_MEEM_CLASSIC to "MeeM Classic",
        BrandThemeConfig.PRESET_MIDNIGHT_NAVY to "Midnight Cinema",
        BrandThemeConfig.PRESET_VELVET_ROSE to "Velvet Rose"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, palette.divider),
            modifier = Modifier
                .widthIn(min = 320.dp, max = 520.dp)
                .heightIn(max = 640.dp)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (existing == null) {
                            stringResource(R.string.profiles_new_title)
                        } else {
                            stringResource(R.string.profiles_edit_title)
                        },
                        color = palette.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    ProfileAvatarBadge(
                        profile = UserProfile(
                            name = name.ifBlank { "Profile" },
                            avatarKey = avatarKey,
                            avatarColorHex = colorHex,
                            isKids = isKids
                        ),
                        size = 46.dp
                    )
                }

                // Name input
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= UserProfile.MAX_NAME_LENGTH) name = it },
                    label = { Text(stringResource(R.string.profiles_name_label)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.primary,
                        unfocusedBorderColor = palette.divider,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Avatar picker (Cloudflare WebP portraits when available, vector icon fallback when offline)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.profiles_avatar_label),
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (remoteAvatars.isNotEmpty()) {
                            remoteAvatars.forEach { avatar ->
                                val key = avatar.normalizedKey()
                                val selected = key.equals(avatarKey, ignoreCase = true)
                                val interaction = remember { MutableInteractionSource() }
                                val focused by interaction.collectIsFocusedAsState()
                                val tileShape = RoundedCornerShape(14.dp)
                                Box(
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(tileShape)
                                        .background(Color(0xFF0A0D16))
                                        .border(
                                            width = if (focused || selected) 2.5.dp else 1.dp,
                                            color = when {
                                                focused -> Color.White
                                                selected -> palette.primary
                                                else -> palette.divider
                                            },
                                            shape = tileShape
                                        )
                                        .clickable(interactionSource = interaction, indication = null) {
                                            avatarKey = key
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = remember(avatar.imageUrl) {
                                            ImageRequest.Builder(context)
                                                .data(avatar.resolvedImageUrl())
                                                .crossfade(true)
                                                .build()
                                        },
                                        contentDescription = avatar.label.ifBlank { key },
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (selected) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(3.dp)
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(palette.primary)
                                                .border(1.dp, Color.White, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = palette.onPrimary,
                                                modifier = Modifier.size(11.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            ProfileAvatarPresets.ALL_KEYS.forEach { key ->
                                val selected = key == avatarKey
                                val interaction = remember { MutableInteractionSource() }
                                val focused by interaction.collectIsFocusedAsState()
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (selected) parseProfileColor(colorHex)
                                            else palette.surfaceElevated
                                        )
                                        .border(
                                            width = if (focused || selected) 2.dp else 1.dp,
                                            color = if (focused) Color.White else if (selected) palette.primary else palette.divider,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable(interactionSource = interaction, indication = null) {
                                            avatarKey = key
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = profileAvatarIcon(key),
                                        contentDescription = key,
                                        tint = if (selected) Color.White else palette.textPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Accent color picker
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.profiles_color_label),
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfileAvatarPresets.ACCENT_COLORS.forEach { hex ->
                            val selected = hex.equals(colorHex, ignoreCase = true)
                            val interaction = remember { MutableInteractionSource() }
                            val focused by interaction.collectIsFocusedAsState()
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(parseProfileColor(hex))
                                    .border(
                                        width = if (focused || selected) 2.5.dp else 1.dp,
                                        color = if (focused || selected) Color.White else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                                    .clickable(interactionSource = interaction, indication = null) {
                                        colorHex = hex
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Per-profile Theme selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.profiles_theme_label),
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        themeOptions.forEach { (key, label) ->
                            val selected = themePreset == key
                            val interaction = remember { MutableInteractionSource() }
                            val focused by interaction.collectIsFocusedAsState()
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            selected -> palette.primary
                                            focused -> palette.primary.copy(alpha = 0.22f)
                                            else -> palette.surfaceElevated
                                        }
                                    )
                                    .border(
                                        width = if (focused) 2.dp else 1.dp,
                                        color = if (focused || selected) palette.primary else palette.divider,
                                        shape = CircleShape
                                    )
                                    .clickable(interactionSource = interaction, indication = null) {
                                        themePreset = key
                                    }
                                    .padding(horizontal = 13.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) palette.onPrimary else palette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Kids Mode Toggle (disabled on Main profile so household always has an adult profile)
                if (existing?.isDefaultMain() != true) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.surfaceElevated)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.profiles_kids_mode_title),
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.profiles_kids_mode_desc),
                                color = palette.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = isKids,
                            onCheckedChange = { checked ->
                                isKids = checked
                                if (checked && (avatarKey == defaultMainAvatarKey || avatarKey == ProfileAvatarPresets.AVATAR_CINEMA)) {
                                    avatarKey = defaultKidsAvatarKey
                                    colorHex = "#F59E0B"
                                } else if (!checked && (avatarKey == defaultKidsAvatarKey || avatarKey == ProfileAvatarPresets.AVATAR_KIDS)) {
                                    avatarKey = defaultMainAvatarKey
                                    colorHex = "#3B82F6"
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFFF59E0B)
                            )
                        )
                    }
                }

                // Optional 4-digit PIN lock
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.profiles_pin_title),
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = rawPin,
                            onValueChange = { input ->
                                val digits = input.filter { it.isDigit() }.take(4)
                                rawPin = digits
                                if (digits.isNotEmpty()) clearPin = false
                            },
                            placeholder = {
                                Text(
                                    text = if (existing?.hasPin() == true) {
                                        stringResource(R.string.profiles_pin_placeholder)
                                    } else {
                                        "0000"
                                    },
                                    fontSize = 12.sp
                                )
                            },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.primary,
                                unfocusedBorderColor = palette.divider,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        if (existing?.hasPin() == true && !clearPin) {
                            OutlinedButton(
                                onClick = {
                                    clearPin = true
                                    rawPin = ""
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.profiles_pin_clear),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                // Save / Cancel / Delete buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canDelete) {
                        TextButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.profiles_delete),
                                color = Color(0xFFEF4444),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text(text = stringResource(R.string.profiles_cancel), color = palette.textSecondary)
                        }
                        Button(
                            onClick = {
                                val pinToSave = rawPin.takeIf { it.length == 4 }
                                onSave(
                                    name.ifBlank { if (isKids) "Kids" else "Profile" },
                                    avatarKey,
                                    colorHex,
                                    isKids,
                                    pinToSave,
                                    clearPin,
                                    themePreset
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.onPrimary
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.profiles_save),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
