package com.rawr.camera.ui.controls

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.rawr.camera.model.GlowStyle
import com.rawr.camera.ui.LocalGlowStyle

/**
 * Shared look of the shutter cluster and the ruler rails. Uses crisp, GPU-cheap
 * tonal accents and soft vector halos instead of stacked RenderEffect blurs so
 * frame pacing stays locked and daylight legibility stays sharp.
 */

/**
 * Thin glowing line along the bottom edge of a ruler rail, faded out towards both ends.
 * [glow] (0..1) scales it so it can animate in and out. Capped at two strokes max
 * (soft halo + crisp core) for GPU efficiency. [Off] draws nothing; [Neon] uses a wider
 * halo and a pale tube-like core.
 */
internal fun DrawScope.drawRulerGlowLine(glow: Float, color: Color, style: GlowStyle = GlowStyle.Soft) {
    if (glow <= .01f || style == GlowStyle.Off) return
    val core = 1.dp.toPx()
    val y = size.height - core
    fun line(alpha: Float, width: Float, tint: Color = color) {
        val c = tint.copy(alpha = alpha * glow)
        drawLine(
            Brush.horizontalGradient(
                0f to Color.Transparent, .12f to c, .88f to c, 1f to Color.Transparent, startX = 0f, endX = size.width
            ),
            Offset(0f, y), Offset(size.width, y), width, cap = StrokeCap.Round
        )
    }
    if (style == GlowStyle.Neon) {
        line(.32f, core * 6f, color)
        line(1f, core * 1.6f, lerp(color, Color.White, .55f))
        return
    }
    line(.24f, core * 4.5f, color)
    line(1f, core * 1.25f, color)
}

/**
 * Highlights an active cluster button's label or icon without GPU-heavy stacked blur
 * passes:
 * - [GlowStyle.Off]: pure crisp content (zero extra pass).
 * - [GlowStyle.Soft]: crisp content with a subtle tonal pill backing behind it.
 * - [GlowStyle.Neon]: bright pale-core accent tint with a single light soft halo.
 *
 * [content] is called with the tint override for Neon's pale core, or null otherwise.
 */
@Composable
internal fun GlowBox(active: Boolean, content: @Composable (tint: Color?) -> Unit) {
    val color = MaterialTheme.colorScheme.primary
    val style = LocalGlowStyle.current
    val highlightModifier = when {
        !active || style == GlowStyle.Off -> Modifier
        style == GlowStyle.Soft -> Modifier.drawBehind {
            val padX = 6.dp.toPx()
            val padY = 2.dp.toPx()
            val pillSize = Size(size.width + padX * 2f, size.height + padY * 2f)
            val radius = CornerRadius(pillSize.height / 2f)
            drawRoundRect(
                color = color.copy(alpha = .16f),
                topLeft = Offset(-padX, -padY),
                size = pillSize,
                cornerRadius = radius
            )
        }
        else -> Modifier.drawBehind {
            val padX = 7.dp.toPx()
            val padY = 3.dp.toPx()
            val pillSize = Size(size.width + padX * 2f, size.height + padY * 2f)
            val radius = CornerRadius(pillSize.height / 2f)
            drawRoundRect(
                color = color.copy(alpha = .24f),
                topLeft = Offset(-padX, -padY),
                size = pillSize,
                cornerRadius = radius
            )
        }
    }
    Box(highlightModifier, contentAlignment = Alignment.Center) {
        if (active && style == GlowStyle.Neon) {
            content(lerp(color, Color.White, .55f))
        } else {
            content(null)
        }
    }
}
