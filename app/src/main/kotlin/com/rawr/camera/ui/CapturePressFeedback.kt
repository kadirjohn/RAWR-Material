package com.rawr.camera.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * Shared press feedback for capture-screen tappables.
 *
 * Bare `Modifier.clickable` renders a square bounded ripple sized to the
 * layout Box, which reads as an ugly square flash on circular buttons and
 * bare text cells. Every helper here clips the ripple to the visible shape
 * and adds a subtle press-dim, so feedback follows the geometry:
 * circle stays circular, pill stays rounded.
 *
 * Order inside: `clip(shape)` first so the ripple is bounded by the shape,
 * then press-dim, then the clickable with an explicit bounded M3 ripple.
 */

/** Clipped-ripple shape for bare viewfinder text cells (lens/mode/strip items). */
internal val CaptureTextRippleShape: Shape = RoundedCornerShape(8.dp)

/** Clipped-ripple shape for the MERGED/FILM side pills. */
internal val CapturePillRippleShape: Shape = RoundedCornerShape(CaptureDimens.CompactParamRadius)

@Composable
internal fun Modifier.capturePressDim(
    interactionSource: MutableInteractionSource,
    pressedAlpha: Float = 1f,
    pressedScale: Float = .94f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (pressed) pressedAlpha else 1f,
        animationSpec = expressiveFastSpring(),
        label = "capturePressDim"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = expressiveFastSpring(),
        label = "capturePressScale"
    )
    return graphicsLayer {
        this.alpha = alpha.coerceIn(0f, 1f)
        scaleX = scale
        scaleY = scale
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.captureClickable(
    shape: Shape,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    pressedScale: Float = .94f,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .clip(shape)
        .capturePressDim(interactionSource, pressedScale = pressedScale)
        .combinedClickable(
            interactionSource = interactionSource,
            indication = ripple(bounded = true),
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onClick = onClick
        )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.captureCombinedClickable(
    shape: Shape,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    pressedAlpha: Float = 1f,
    pressedScale: Float = .94f,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .clip(shape)
        .capturePressDim(interactionSource, pressedAlpha = pressedAlpha, pressedScale = pressedScale)
        .combinedClickable(
            interactionSource = interactionSource,
            indication = ripple(bounded = true),
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onLongClickLabel = onLongClickLabel,
            onLongClick = onLongClick,
            onDoubleClick = onDoubleClick,
            onClick = onClick
        )
}

/**
 * Long-press help for viewfinder controls, like the Settings "!" notes:
 * shown as the centred viewfinder overlay ([ControlHelpOverlay]), or a toast
 * where no overlay host is provided.
 */
@Composable
internal fun rememberControlHelp(): (String) -> Unit {
    val host = LocalControlHelp.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = LocalCaptureHaptics.current
    return remember(host, context, haptics) {
        { text: String ->
            haptics.longPress()
            if (host != null) host.show(text)
            else android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
        }
    }
}

/** Like [rememberControlHelp], with one action button on the card (e.g. UNDO, RESET ALL). */
@Composable
internal fun rememberControlHelpAction(): (text: String, actionLabel: String, action: () -> Unit) -> Unit {
    val host = LocalControlHelp.current
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember(host, context) {
        { text: String, label: String, action: () -> Unit ->
            if (host != null) host.show(text, label, action)
            else android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
        }
    }
}
