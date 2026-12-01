package com.eliteprime.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import com.eliteprime.app.R
import com.eliteprime.app.ui.theme.AppColors

@Composable
fun ArenaLiveLogo(
    modifier: Modifier = Modifier,
    textSize: TextUnit = 20.sp,
    useImage: Boolean = true
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        if (useImage) {
            // Rough mapping from textSize to image height
            val imageHeight = (textSize.value * 1.5).dp
            Image(
                painter = painterResource(id = R.drawable.app_logo),
                contentDescription = "GHOST TV",
                modifier = modifier.height(imageHeight),
                contentScale = ContentScale.Fit
            )
        } else {
            Row(
                modifier = modifier,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "GHOST",
                    fontSize = textSize,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = " TV",
                    fontSize = textSize,
                    color = AppColors.ArenaOrange,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
