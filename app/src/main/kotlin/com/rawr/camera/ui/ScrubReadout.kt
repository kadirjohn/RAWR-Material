package com.rawr.camera.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * While a viewfinder control is scrubbed (finger down and moved), its title and current value are
 * mirrored in a large readout at the top of the viewfinder: the finger covers the control itself.
 */
internal object ScrubReadout {
    /** testTag of the control being scrubbed, null when none. */
    var activeTag by mutableStateOf<String?>(null)
    var title by mutableStateOf("")
    var value by mutableStateOf("")
    /** Neighbouring values for the scale under the readout (empty: no scale) and the current one's index. */
    var scale by mutableStateOf<List<String>>(emptyList())
    var scaleIndex by mutableStateOf(-1)
    var fractionalOffset by mutableFloatStateOf(0f)
        private set

    fun publish(tag: String, title: String, value: String, scale: List<String> = emptyList(), scaleIndex: Int = -1,
                fractionalOffset: Float = 0f) {
        activeTag = tag
        this.title = title
        this.value = value
        this.scale = scale
        this.scaleIndex = scaleIndex
        this.fractionalOffset = fractionalOffset.coerceIn(-1f, 1f)
    }
}

/** Up to [radius] labels on each side of [index] in [labels]: the scale slice and the current index in it. */
internal fun scaleAround(labels: List<String>, index: Int, radius: Int = 3): Pair<List<String>, Int> {
    if (index !in labels.indices) return emptyList<String>() to -1
    val from = (index - radius).coerceAtLeast(0)
    val to = (index + radius).coerceAtMost(labels.lastIndex)
    return labels.subList(from, to + 1) to (index - from)
}

/** Translucent rounded backing for a viewfinder control; red outline while it is being scrubbed. */
@Composable
internal fun Modifier.viewfinderChip(active: Boolean = false): Modifier {
    if (LocalLookPanel.current) return this
    val shape = CapturePalette.shape()
    // Ornaments off: an inactive control is just its (shadowed) text; the active one keeps its outline.
    if (!CapturePalette.valueBackgrounds) {
        return if (active) this.border(1.dp, CaptureColors.Accent, shape) else this
    }
    // Rawr 17U fork, flat controls (CaptureFlat): one dark fill, an outline only on the control in hand.
    if (CaptureFlat.on) {
        return this.flatPanel(CaptureFlat.Fill, shape, overPicture = true)
            .border(1.dp, if (active) CaptureColors.Accent else Color.Transparent, shape)
    }
    return this
        .background(Color.Black.copy(alpha = .55f), shape)
        .border(1.dp, if (active) CaptureColors.Accent else CaptureColors.Outline, shape)
}

/**
 * Marks this control as scrubbed once the finger moves past touch slop, until it lifts. Observes the
 * Initial pass only, so the control's own drag handling is untouched.
 */
internal fun Modifier.observeScrub(tag: String, onPressed: (Boolean) -> Unit): Modifier = pointerInput(tag) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        try {
            onPressed(true)
            var moved = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (!moved && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    moved = true
                    ScrubReadout.activeTag = tag
                }
            }
        } finally {
            onPressed(false)
            if (ScrubReadout.activeTag == tag) ScrubReadout.activeTag = null
        }
    }
}

@Composable
internal fun ScrubReadoutOverlay(modifier: Modifier = Modifier) {
    // Keep the last value while fading out.
    var shownTitle by remember { mutableStateOf("") }
    var shownValue by remember { mutableStateOf("") }
    var shownScale by remember { mutableStateOf<List<String>>(emptyList()) }
    var shownIndex by remember { mutableStateOf(-1) }
    val visible = ScrubReadout.activeTag != null
    val offset by animateFloatAsState(
        if (visible) ScrubReadout.fractionalOffset else 0f,
        if (visible) snap() else detentSpring(),
        label = "scrub settle"
    )
    if (visible) {
        shownTitle = ScrubReadout.title
        shownValue = ScrubReadout.value
        shownScale = ScrubReadout.scale
        shownIndex = ScrubReadout.scaleIndex
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(90)) + scaleIn(snappySpring(), initialScale = .92f),
        exit = fadeOut(tween(180, delayMillis = 250)) + scaleOut(tween(180, delayMillis = 250), targetScale = .96f),
        modifier = modifier
    ) {
        // Rawr 17U fork: a slim capsule - title and value on one line - over a fine tick ruler (the scale's
        // neighbours as ticks, the current one a red index), near the top edge, so it hides little of the picture.
        val boxed = CapturePalette.valueBackgrounds
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier
                    .then(
                        if (boxed) Modifier.background(Color.Black.copy(alpha = .47f), RoundedCornerShape(50))
                        else Modifier
                    )
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    shownTitle,
                    color = Color.White.copy(alpha = .6f),
                    fontFamily = CaptureMono,
                    fontSize = 8.sp,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    style = ViewfinderTextStyle
                )
                Text(
                    shownValue,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    style = ViewfinderTextStyle
                )
            }
            if (CapturePalette.dragScale && shownScale.size > 1 && shownIndex in shownScale.indices) {
                val accent = CaptureColors.Accent
                val measurer = rememberTextMeasurer()
                val labelStyle = TextStyle(fontSize = 8.sp, fontFamily = CaptureMono, color = Color.White.copy(alpha = .78f))
                val labels = remember(shownScale, labelStyle, measurer) {
                    shownScale.map { measurer.measure(it, labelStyle, maxLines = 1) }
                }
                Canvas(
                    Modifier.padding(top = 4.dp).size(width = 216.dp, height = 22.dp).rulerEdgeFade()
                ) {
                    val centerX = size.width / 2f
                    val spacing = 34.dp.toPx()
                    for ((i, label) in labels.withIndex()) {
                        val x = centerX + (i - shownIndex - offset) * spacing
                        drawLine(Color.White.copy(alpha = .5f), Offset(x, 1.dp.toPx()), Offset(x, 5.dp.toPx()), 1.dp.toPx())
                        if (i != shownIndex && kotlin.math.abs(x - centerX) > spacing * .65f) {
                            drawText(label, topLeft = Offset(x - label.size.width / 2f, 7.dp.toPx()))
                        }
                    }
                    drawLine(accent, Offset(centerX, 0f), Offset(centerX, 7.dp.toPx()), 1.5.dp.toPx())
                }
            }
        }
    }
}

internal fun Modifier.rulerEdgeFade(): Modifier = graphicsLayer {
    compositingStrategy = CompositingStrategy.Offscreen
}.drawWithContent {
    drawContent()
    drawRect(
        Brush.horizontalGradient(0f to Color.Transparent, .13f to Color.White, .87f to Color.White, 1f to Color.Transparent),
        blendMode = BlendMode.DstIn
    )
}
