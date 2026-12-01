package com.eliteprime.app.ui.tv.core

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun NeonPrimaryTvButton(
    text: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "neonButtonScale"
    )

    val baseModifier = modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawBehind {
            if (isFocused) {
                // Outer diffused neon bloom
                drawRoundRect(
                    color = Color(0x6600E5FF),
                    size = Size(size.width + 16.dp.toPx(), size.height + 10.dp.toPx()),
                    topLeft = Offset(-8.dp.toPx(), -5.dp.toPx()),
                    cornerRadius = CornerRadius(14.dp.toPx())
                )
            }
        }
        .clip(RoundedCornerShape(8.dp))
        .background(
            if (isFocused) Color(0xFF00E5FF) else Color(0x2200E5FF)
        )
        .border(
            width = if (isFocused) 2.dp else 1.2.dp,
            color = if (isFocused) Color(0xFFE0FFFF) else Color(0x6600E5FF),
            shape = RoundedCornerShape(8.dp)
        )
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
        .padding(horizontal = 18.dp, vertical = 9.dp)

    val finalModifier = if (focusRequester != null) {
        baseModifier.focusRequester(focusRequester)
    } else {
        baseModifier
    }

    Box(modifier = finalModifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            icon?.let {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = if (isFocused) Color(0xFF0B0E14) else Color(0xFF00E5FF),
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = text,
                color = if (isFocused) Color(0xFF0B0E14) else Color(0xFF00E5FF),
                fontSize = 13.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun NeonSecondaryTvButton(
    text: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "secButtonScale"
    )

    val baseModifier = modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawBehind {
            if (isFocused) {
                drawRoundRect(
                    color = Color(0x4400E5FF),
                    size = Size(size.width + 10.dp.toPx(), size.height + 6.dp.toPx()),
                    topLeft = Offset(-5.dp.toPx(), -3.dp.toPx()),
                    cornerRadius = CornerRadius(12.dp.toPx())
                )
            }
        }
        .clip(RoundedCornerShape(8.dp))
        .background(
            if (isFocused) Color(0x331E2A38) else Color(0x22FFFFFF)
        )
        .border(
            width = if (isFocused) 1.5.dp else 1.dp,
            color = if (isFocused) Color(0xFF00E5FF) else Color(0x2BFFFFFF),
            shape = RoundedCornerShape(8.dp)
        )
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
        .padding(horizontal = 16.dp, vertical = 9.dp)

    val finalModifier = if (focusRequester != null) {
        baseModifier.focusRequester(focusRequester)
    } else {
        baseModifier
    }

    Box(modifier = finalModifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            icon?.let {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = if (isFocused) Color(0xFF00E5FF) else Color(0xFFD1D5DB),
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = text,
                color = if (isFocused) Color.White else Color(0xFFD1D5DB),
                fontSize = 13.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}
