package com.eliteprime.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.ui.theme.LocalBrandConfig
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.theme.LocalControlPlaneConfig

@Composable
fun MeemLogo(
    modifier: Modifier = Modifier,
    textSize: TextUnit = 20.sp,
    useImage: Boolean = true
) {
    val brandConfig = LocalBrandConfig.current
    val controlConfig = LocalControlPlaneConfig.current
    val palette = LocalBrandPalette.current
    val displayName = brandConfig.resolvedAppName()
    val remoteLogoUrl = brandConfig.resolvedInsideLogoUrl() ?: controlConfig.resolvedInAppLogoUrl()
    val accentColor = palette.primary
    val isCustomBrand = brandConfig.isCustomBrandName()
    var remoteLogoFailed by remember(remoteLogoUrl) { mutableStateOf(false) }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        if (useImage && remoteLogoUrl != null && !remoteLogoFailed) {
            val imageHeight = (textSize.value * 1.5).dp
            AsyncImage(
                model = remoteLogoUrl,
                contentDescription = displayName,
                onError = { remoteLogoFailed = true },
                modifier = modifier
                    .height(imageHeight)
                    .widthIn(max = (textSize.value * 7.5).dp),
                contentScale = ContentScale.Fit
            )
        } else if (useImage && !isCustomBrand) {
            val imageHeight = (textSize.value * 1.5).dp
            Image(
                painter = painterResource(id = R.drawable.app_logo),
                contentDescription = displayName,
                modifier = modifier.height(imageHeight),
                contentScale = ContentScale.Fit
            )
        } else {
            val parts = remember(displayName) { displayName.split(" ", limit = 2) }
            val badgeSize = (textSize.value * 1.35f).coerceIn(22f, 36f).dp
            Row(
                modifier = modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (useImage) {
                    Box(
                        modifier = Modifier
                            .size(badgeSize)
                            .clip(RoundedCornerShape(7.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(palette.primary, palette.secondary)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = brandConfig.resolvedBrandMonogram(),
                            color = palette.onPrimary,
                            fontSize = (textSize.value * 0.72f).coerceIn(12f, 20f).sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = parts.firstOrNull().orEmpty().ifBlank { displayName },
                        fontSize = textSize,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (parts.size > 1 && parts[1].isNotBlank()) {
                        Text(
                            text = " ${parts[1]}",
                            fontSize = textSize,
                            color = accentColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
