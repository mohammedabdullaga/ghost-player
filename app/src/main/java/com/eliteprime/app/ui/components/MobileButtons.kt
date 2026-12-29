package com.eliteprime.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.theme.LocalBrandShapes

@Composable
fun MobilePrimaryButton(
    text: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    Surface(
        onClick = onClick,
        modifier = modifier.height(38.dp),
        shape = shapes.buttonShape,
        color = palette.primary,
        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.85f)),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            icon?.let {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = palette.onPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = text,
                color = palette.onPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MobileSecondaryButton(
    text: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    Surface(
        onClick = onClick,
        modifier = modifier.height(38.dp),
        shape = shapes.buttonShape,
        color = palette.surfaceElevated,
        border = BorderStroke(1.dp, palette.divider)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            icon?.let {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = palette.textPrimary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = text,
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Unified mobile filter / date / category pill chip adapting to Cloudflare button shape & palette.
 */
@Composable
fun MeemMobilePillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    badge: String? = null
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    Surface(
        onClick = onClick,
        modifier = modifier.height(36.dp),
        shape = shapes.chipShape,
        color = if (selected) palette.primary.copy(alpha = 0.20f) else palette.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) palette.primary else palette.divider
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) palette.primary else palette.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                color = if (selected) palette.textPrimary else palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!badge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.background)
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = badge,
                        color = palette.primary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
