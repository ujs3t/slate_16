package com.example.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SlateColors
import kotlin.math.cos
import kotlin.math.sin

/** Circle icon button (search-menu-btn, back-button, etc.) from style.css. */
@Composable
fun CircleIconButton(
    icon: ImageVector,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .shadow(16.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape)
            .background(SlateColors.ButtonBackground)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = SlateColors.White,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * The `.loader-spinner` from style.css: 5 white dots on a 60dp circle, the whole ring
 * rotates over 1.5s and each dot fades in and out with a 0.3s stagger.
 */
@Composable
fun SlateSpinner(modifier: Modifier = Modifier, size: Dp = 60.dp, dotSize: Dp = 8.dp) {
    val transition = rememberInfiniteTransition(label = "spinner")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "spinnerProgress",
    )
    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = progress * 360f },
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val radius = 22.dp.toPx()
        val dot = dotSize.toPx() / 2f
        for (i in 0 until 5) {
            val angle = Math.toRadians((i * 72).toDouble())
            val position = Offset(
                center.x + (radius * cos(angle)).toFloat(),
                center.y + (radius * sin(angle)).toFloat(),
            )
            // dot-fade keyframes: 0 0% / 0 25% / .4 37.5% / 1 50% / 1 75% / .4 87.5% / 0 100%
            val p = (progress + i * 0.2f) % 1f
            val alpha = when {
                p < 0.25f -> 0f
                p < 0.375f -> 0.4f * (p - 0.25f) / 0.125f
                p < 0.5f -> 0.4f + 0.6f * (p - 0.375f) / 0.125f
                p < 0.75f -> 1f
                p < 0.875f -> 1f - 0.6f * (p - 0.75f) / 0.125f
                else -> 0.4f * (1f - (p - 0.875f) / 0.125f)
            }
            drawCircle(color = Color.White.copy(alpha = alpha), radius = dot, center = position)
        }
    }
}

/**
 * Gives the layout a negative top margin (CSS `margin-top: -120px`).
 * Unlike `offset`, this changes the size the parent reserves.
 */
fun Modifier.negativeTopMargin(amount: Dp): Modifier = this.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = amount.roundToPx()
    layout(placeable.width, placeable.height - shift) {
        placeable.place(0, -shift)
    }
}

/**
 * The web app's .ios-glow::before rule: a 0.8px inset highlight at 28% white, faded out in
 * the middle of each edge (mask-image: linear-gradient 135deg).
 */
fun Modifier.iosGlow(
    shape: androidx.compose.ui.graphics.Shape,
    width: androidx.compose.ui.unit.Dp = 0.8.dp,
): Modifier = this.border(
    width = width,
    brush = androidx.compose.ui.graphics.Brush.linearGradient(
        colorStops = arrayOf(
            0f to androidx.compose.ui.graphics.Color.White.copy(alpha = 0.28f),
            0.15f to androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f),
            0.32f to androidx.compose.ui.graphics.Color.Transparent,
            0.68f to androidx.compose.ui.graphics.Color.Transparent,
            0.85f to androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f),
            1f to androidx.compose.ui.graphics.Color.White.copy(alpha = 0.28f),
        ),
    ),
    shape = shape,
)

/** The web .ios-switch: 51x31, #39393D off, #30D158 on, white 27px knob with a shadow. */
@Composable
fun IosSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val knobX by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = androidx.compose.animation.core.tween(300),
        label = "knob",
    )
    val track by androidx.compose.animation.animateColorAsState(
        targetValue = if (checked) androidx.compose.ui.graphics.Color(0xFF30D158) else androidx.compose.ui.graphics.Color(0xFF39393D),
        animationSpec = androidx.compose.animation.core.tween(300),
        label = "track",
    )
    Box(
        modifier = modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(RoundedCornerShape(31.dp))
            .background(track)
            .clickable { onCheckedChange(!checked) },
    ) {
        Box(
            modifier = Modifier
                .offset(x = knobX, y = 2.dp)
                .size(27.dp)
                .shadow(5.dp, CircleShape, ambientColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.3f), spotColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.3f))
                .clip(CircleShape)
                .background(androidx.compose.ui.graphics.Color.White),
        )
    }
}
