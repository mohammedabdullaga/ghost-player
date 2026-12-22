package com.eliteprime.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.theme.LocalControlPlaneConfig

@Composable
fun MeemLogo(
    modifier: Modifier = Modifier,
    textSize: TextUnit = 20.sp,
    useImage: Boolean = true
) {
    val controlConfig = LocalControlPlaneConfig.current
    val displayName = controlConfig.resolvedDisplayName()
    val remoteLogoUrl = controlConfig.resolvedInAppLogoUrl()
    val accentColor = remember(controlConfig.primaryAccentHex) {
        controlConfig.primaryAccentColorArgb()?.let { Color(it) } ?: AppColors.MeemAccent
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        if (useImage) {
            // Rough mapping from textSize to image height
            val imageHeight = (textSize.value * 1.5).dp
            val fallbackPainter = painterResource(id = R.drawable.app_logo)
            if (remoteLogoUrl != null) {
                AsyncImage(
                    model = remoteLogoUrl,
                    contentDescription = displayName,
                    placeholder = fallbackPainter,
                    error = fallbackPainter,
                    modifier = modifier.height(imageHeight),
                    contentScale = ContentScale.Fit
                )
            } else {
                Image(
                    painter = fallbackPainter,
                    contentDescription = displayName,
                    modifier = modifier.height(imageHeight),
                    contentScale = ContentScale.Fit
                )
            }
        } else {
            val parts = remember(displayName) { displayName.split(" ", limit = 2) }
            Row(
                modifier = modifier,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = parts.firstOrNull().orEmpty().ifBlank { "MeeM" },
                    fontSize = textSize,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                if (parts.size > 1 && parts[1].isNotBlank()) {
                    Text(
                        text = " ${parts[1]}",
                        fontSize = textSize,
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
