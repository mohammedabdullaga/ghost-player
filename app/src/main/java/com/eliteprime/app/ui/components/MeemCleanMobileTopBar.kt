package com.eliteprime.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eliteprime.app.R
import com.eliteprime.app.ui.theme.AppColors

@Composable
fun MeemCleanMobileTopBar(
    onBack: (() -> Unit)? = null,
    onSearchClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(AppColors.Canvas)
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = brandStyle.railShape,
            color = AppColors.CanvasElevated.copy(alpha = 0.94f),
            border = BorderStroke(brandStyle.borderWidthDp, AppColors.Outline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onBack != null) {
                        Surface(
                            onClick = onBack,
                            shape = brandStyle.navItemShape,
                            color = AppColors.Surface,
                            border = BorderStroke(brandStyle.borderWidthDp, AppColors.Outline),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = AppColors.TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    MeemLogo(
                        height = 28.dp,
                        maxWidth = 132.dp
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Compact command search pill
                    Surface(
                        onClick = onSearchClick,
                        shape = brandStyle.chipShape,
                        color = AppColors.Surface,
                        border = BorderStroke(brandStyle.borderWidthDp, AppColors.Outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.nav_search),
                                tint = AppColors.Brand,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.nav_search),
                                color = AppColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    com.eliteprime.app.ui.screens.profiles.ProfileAvatarChip(
                        profile = com.eliteprime.app.ui.theme.LocalActiveProfile.current,
                        onClick = com.eliteprime.app.ui.theme.LocalOpenProfilePicker.current,
                        compact = true
                    )
                }
            }
        }
    }
}
