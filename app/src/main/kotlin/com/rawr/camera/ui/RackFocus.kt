package com.rawr.camera.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.SetManualFocus
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.FocusMode
import kotlinx.coroutines.delay

/**
 * Rawr 17U fork: RACK FOCUS, in video with MF. A and B keep two focus positions (a tap on each stores where the
 * focus is now); the third key glides the focus to the other one, smoothly (a long press opens the times to pick:
 * 1, 2, 4, 6 or 10 s). Works while recording. The points are forgotten when the lens changes.
 */
internal object RackFocusState {
    var a by mutableStateOf<Float?>(null)
    var b by mutableStateOf<Float?>(null)
    var seconds by mutableStateOf(2)
    var lensId by mutableStateOf<String?>(null)
    /** The glide running: from, to, its start (nanoTime); null = none. */
    var run by mutableStateOf<Triple<Float, Float, Long>?>(null)
}

private val Durations = listOf(1, 2, 4, 6, 10)

@Composable
internal fun RackFocusBar(state: CaptureUiState, dispatch: CaptureDispatch, modifier: Modifier) {
    val shown = state.captureMode == CaptureMode.Video && state.focus.mode == FocusMode.Mf &&
        state.capabilities.manualFocus.supported
    val haptics = LocalCaptureHaptics.current
    val lens = state.selectedLensId
    LaunchedEffect(lens) {
        if (RackFocusState.lensId != lens) {
            RackFocusState.lensId = lens
            RackFocusState.a = null
            RackFocusState.b = null
            RackFocusState.run = null
        }
    }
    val latestDispatch by rememberUpdatedState(dispatch)
    val run = RackFocusState.run
    LaunchedEffect(run) {
        val (from, to, start) = run ?: return@LaunchedEffect
        val totalNs = RackFocusState.seconds * 1_000_000_000L
        android.util.Log.i("RawrRack", String.format(java.util.Locale.US, "RACK_FOCUS_START from=%.3f to=%.3f ms=%d", from, to, totalNs / 1_000_000))
        while (true) {
            val t = ((System.nanoTime() - start).toDouble() / totalNs).coerceIn(0.0, 1.0).toFloat()
            // Ease in and out, as a focus puller's hand starts and stops.
            val eased = t * t * (3f - 2f * t)
            latestDispatch(SetManualFocus(from + (to - from) * eased))
            if (t >= 1f) break
            delay(33)
        }
        android.util.Log.i("RawrRack", String.format(java.util.Locale.US, "RACK_FOCUS_END to=%.3f", to))
        RackFocusState.run = null
    }
    Box(modifier) {
        AnimatedVisibility(
            visible = shown,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 8.dp),
            enter = fadeIn(tween(150)) + scaleIn(snappySpring(), initialScale = 0.92f),
            exit = fadeOut(tween(110))
        ) {
            val colorScheme = MaterialTheme.colorScheme
            var timesOpen by remember { mutableStateOf(false) }
            val rackTimes = {
                Durations.map { s -> ChoiceItem("${s}s", "Glide", s == RackFocusState.seconds, "rack_time_$s") { RackFocusState.seconds = s } }
            }
            val now = state.focus.mfNormalized
            val a = RackFocusState.a
            val b = RackFocusState.b
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
                contentColor = colorScheme.onSurface,
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
                tonalElevation = 4.dp,
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .width(IntrinsicSize.Max)
                        .padding(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    RackKey(
                        label = "A",
                        lit = a != null,
                        showDot = a != null,
                        tag = "rack_focus_a",
                        onClick = { haptics.selection(); RackFocusState.a = now },
                        onLongClick = { haptics.longPress(); RackFocusState.a = null }
                    )
                    RackKey(
                        label = "B",
                        lit = b != null,
                        showDot = b != null,
                        tag = "rack_focus_b",
                        onClick = { haptics.selection(); RackFocusState.b = now },
                        onLongClick = { haptics.longPress(); RackFocusState.b = null }
                    )
                    val ready = a != null && b != null
                    val running = RackFocusState.run != null
                    Box(Modifier.fillMaxWidth()) {
                        RackKey(
                            label = "⇄ ${RackFocusState.seconds}s",
                            lit = ready && !running,
                            pulsing = running,
                            tag = "rack_focus_go",
                            onClick = {
                                if (a != null && b != null && RackFocusState.run == null) {
                                    haptics.selection()
                                    // To whichever point is farther from where the focus is now.
                                    val to = if (kotlin.math.abs(now - a) > kotlin.math.abs(now - b)) a else b
                                    RackFocusState.run = Triple(now, to, System.nanoTime())
                                }
                            },
                            onLongClick = {
                                haptics.longPress()
                                // Dec 19: the times open to pick from (Choices.kt), not stepped.
                                if (openChoices("rack_time", "RACK", rackTimes())) timesOpen = true
                            }
                        )
                        ChoiceMenu(timesOpen, { timesOpen = false }, "RACK", rackTimes(), state.orientation)
                    }
                }
            }
        }
    }
}

@Composable
private fun RackKey(
    label: String,
    lit: Boolean,
    tag: String,
    showDot: Boolean = false,
    pulsing: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val keyShape = RoundedCornerShape(13.dp)
    val pulse = if (pulsing) {
        val transition = rememberInfiniteTransition(label = "rackGlidePulse")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(520),
                repeatMode = RepeatMode.Reverse
            ),
            label = "rackGlidePulseVal"
        ).value
    } else {
        0f
    }
    val targetContainer = when {
        pulsing -> lerp(colorScheme.primaryContainer, colorScheme.primary, 0.34f * pulse)
        lit -> colorScheme.primaryContainer
        else -> colorScheme.surfaceContainerHigh
    }
    val targetContent = when {
        pulsing -> lerp(colorScheme.onPrimaryContainer, colorScheme.onPrimary, 0.34f * pulse)
        lit -> colorScheme.onPrimaryContainer
        else -> colorScheme.onSurface
    }
    val targetBorder = when {
        pulsing -> colorScheme.primary.copy(alpha = 0.55f + 0.35f * pulse)
        lit -> colorScheme.primary.copy(alpha = 0.45f)
        else -> colorScheme.outlineVariant.copy(alpha = 0.24f)
    }
    val containerColor by animateColorAsState(targetContainer, captureColorSpec(), label = "rackKeyBg")
    val contentColor by animateColorAsState(targetContent, captureColorSpec(), label = "rackKeyFg")
    val borderColor by animateColorAsState(targetBorder, captureColorSpec(), label = "rackKeyBorder")
    val dotColor by animateColorAsState(
        if (showDot) colorScheme.primary else Color.Transparent,
        captureColorSpec(),
        label = "rackKeyDot"
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(min = 58.dp)
            .graphicsLayer {
                if (pulsing) {
                    val s = 1f + 0.045f * pulse
                    scaleX = s
                    scaleY = s
                }
            }
            .testTag(tag)
            .captureCombinedClickable(
                shape = keyShape,
                pressedScale = 0.92f,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = keyShape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = contentColor,
                fontFamily = CaptureMono,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            if (showDot) {
                Spacer(Modifier.width(5.dp))
                Box(
                    Modifier
                        .size(6.dp)
                        .background(dotColor, CircleShape)
                )
            }
        }
    }
}
