package com.rawr.camera.ui

import com.rawr.camera.i18n.tr
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.ChevronLeft
import com.rawr.camera.ui.icons.rounded.ChevronRight

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Rawr 17U fork: the first start's choice of capture screen (Paulo, Dec 8, mock-up B). The real capture screen runs
 * under a card that names it: its buttons work, a swipe on the card (or its arrows) steps through Studio, Minimal,
 * Classic and Original (Ed's own screen, #188), the dots pick the colour, and "Use this" keeps both. Shown once, also after updating from a
 * version without it; Settings > Display & Control > Layout changes it later.
 */
@Composable
internal fun FirstRunChooser() {
    if (DockLayout.setupDone) return
    val context = LocalContext.current
    val haptics = LocalCaptureHaptics.current
    val colorScheme = MaterialTheme.colorScheme
    var lastStepDir by remember { mutableIntStateOf(1) }
    // Studio, Minimal, Classic, Original: the arrows and a swipe step through them, round.
    fun step(by: Int) {
        haptics.selection()
        lastStepDir = if (by >= 0) 1 else -1
        DockLayout.setStyle(context, (DockLayout.style + by + 4) % 4)
    }
    Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        var drag by remember { mutableFloatStateOf(0f) }
        Surface(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (kotlin.math.abs(drag) > 48.dp.toPx()) step(if (drag < 0) 1 else -1)
                            drag = 0f
                        },
                        onDragCancel = { drag = 0f },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            drag += amount
                        }
                    )
                },
            shape = RoundedCornerShape(28.dp),
            color = colorScheme.surfaceContainerLow.copy(alpha = 0.95f),
            contentColor = colorScheme.onSurface,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.30f)),
            tonalElevation = 6.dp,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Text(
                    text = tr("CHOOSE YOUR CAPTURE SCREEN"),
                    color = colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                    textAlign = TextAlign.Center
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("first_run_prev")
                            .captureClickable(shape = CircleShape, pressedScale = 0.90f) { step(-1) },
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurface,
                        border = BorderStroke(0.75.dp, colorScheme.outlineVariant.copy(alpha = 0.25f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.ChevronLeft,
                                contentDescription = tr("Previous"),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    AnimatedContent(
                        targetState = DockLayout.style,
                        transitionSpec = {
                            val dir = if (lastStepDir >= 0) 1 else -1
                            (slideInHorizontally(expressiveFastSpring()) { dir * it / 3 } + fadeIn(tween(150))) togetherWith
                                (slideOutHorizontally(tween(110)) { -dir * it / 3 } + fadeOut(tween(100)))
                        },
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(1f),
                        label = "firstRunStyleTitle"
                    ) { style ->
                        val title = when (style) {
                            0 -> "Studio"
                            1 -> "Minimal"
                            2 -> "Classic"
                            else -> "Original"
                        }
                        Text(
                            text = tr(title),
                            color = colorScheme.onSurface,
                            style = MaterialTheme.typography.titleLarge,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("first_run_next")
                            .captureClickable(shape = CircleShape, pressedScale = 0.90f) { step(1) },
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurface,
                        border = BorderStroke(0.75.dp, colorScheme.outlineVariant.copy(alpha = 0.25f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = tr("Next"),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                AnimatedContent(
                    targetState = DockLayout.style,
                    transitionSpec = {
                        val dir = if (lastStepDir >= 0) 1 else -1
                        (slideInHorizontally(expressiveFastSpring()) { dir * it / 4 } + fadeIn(tween(160))) togetherWith
                            (slideOutHorizontally(tween(110)) { -dir * it / 4 } + fadeOut(tween(100)))
                    },
                    contentAlignment = Alignment.Center,
                    label = "firstRunStyleDesc"
                ) { style ->
                    Text(
                        text = tr(
                            when (style) {
                                0 -> "Options above the picture, values and lenses below, Fn for the rest."
                                1 -> "More picture, less around it: the values in one slim line, the options in a drawer (tap the handle above the picture)."
                                2 -> "Rawr's screen before these: values by the shutter, sliders on the picture."
                                else -> "Ed's own Rawr screen: controls you place yourself (hold the buttons by the shutter)."
                            }
                        ),
                        color = colorScheme.onSurface,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Text(
                    text = tr("Try it: the buttons work. Swipe here for the others."),
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
                if (DockLayout.on) {
                    Text(
                        text = tr("Arrange its buttons any time: Fn > EDIT."),
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(0, 1, 2, 3).forEach { page ->
                        val active = DockLayout.style == page
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 20.dp else 7.dp,
                            animationSpec = expressiveSpatialSpring(),
                            label = "firstRunPageDotWidth"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (active) colorScheme.primary else colorScheme.outlineVariant,
                            animationSpec = captureColorSpec(),
                            label = "firstRunPageDotColor"
                        )
                        Box(
                            Modifier
                                .size(width = dotWidth, height = 7.dp)
                                .background(dotColor, CircleShape)
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ThemePreset.entries.filter { it != ThemePreset.Custom }.forEach { preset ->
                        val selected = CapturePalette.preset == preset
                        val swatchColor = if (preset == ThemePreset.Monet && CapturePalette.isMonetActive) {
                            colorScheme.primary
                        } else {
                            Color(preset.accent)
                        }
                        val swatchSize by animateDpAsState(
                            targetValue = if (selected) 24.dp else 19.dp,
                            animationSpec = expressiveSpatialSpring(),
                            label = "firstRunSwatchSize"
                        )
                        val ringColor by animateColorAsState(
                            targetValue = if (selected) colorScheme.onSurface else colorScheme.outlineVariant.copy(alpha = 0.55f),
                            animationSpec = captureColorSpec(),
                            label = "firstRunSwatchRing"
                        )
                        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(swatchSize)
                                    .testTag("first_run_theme_${preset.name.lowercase()}")
                                    .captureClickable(shape = CircleShape, pressedScale = 0.88f) {
                                        haptics.selection()
                                        CapturePalette.selectPreset(preset)
                                    }
                                    .border(if (selected) 2.dp else 1.dp, ringColor, CircleShape)
                                    .padding(if (selected) 3.dp else 0.dp)
                                    .background(swatchColor, CircleShape)
                            )
                        }
                    }
                }
                Text(
                    text = tr(CapturePalette.preset.label),
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.sp
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("first_run_confirm")
                        .captureClickable(shape = CircleShape, pressedScale = 0.96f) {
                            haptics.selection()
                            DockLayout.finishSetup(context)
                        },
                    shape = CircleShape,
                    color = colorScheme.primary,
                    contentColor = colorScheme.onPrimary
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tr("Use this"),
                            color = colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Text(
                    text = tr("Change it any time in Settings > Display & Control > Layout"),
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Rawr 17U fork: while EDIT is on, what each gesture does (Paulo, Dec 8), at the top of the picture. It takes
 * no touches, so the keys under it still work.
 */
@Composable
internal fun EditHint() {
    if (!DockLayout.on || !DockLayout.editing) return
    // Centred in the room the rows, columns and lists leave free (DockLayout.occupied; iG0Lka_ru, Dec 9: centred on the
    // whole screen it covered the keys where the rows under the picture sit over it; Paulo: in the middle of what is
    // free, clear of any list opened). Held sideways it turns like the keys and sits on the picture between the Fn
    // column and the panel beside it.
    var origin by remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val occupied = DockLayout.occupied.toMap()
    val sideways = PanelPlace.sideways
    // Turned like the keys whenever they are: beside the picture, or kept at the bottom with the phone sideways.
    val turned = sideways || PanelPlace.keptLandscape
    val turn = DeviceLandscapeSide.turnDegrees
    androidx.compose.ui.layout.Layout(
        modifier = Modifier.fillMaxSize().onGloballyPositioned { origin = it.boundsInRoot().topLeft },
        content = { EditHintCard() }
    ) { measurables, constraints ->
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val pad = 12.dp.toPx()
        // Into this layout's own pixels.
        val rects = occupied.mapValues { (_, r) -> r.translate(-origin.x, -origin.y) }
        var l = 0f; var t = 0f; var r = w; var b = h
        val area = rects["picture"]
        if (sideways && area != null) {
            l = area.left; t = area.top; r = area.right; b = area.bottom
            rects.filterKeys { it != "picture" }.values.filter { it.overlaps(area) }.forEach { o ->
                if (o.center.x < area.center.x) l = maxOf(l, o.right) else r = minOf(r, o.left)
            }
            rects["top"]?.let { if (it.bottom in t..b && it.overlaps(area)) t = maxOf(t, it.bottom) }
        } else {
            rects.values.forEach { o ->
                if (o.center.y < h / 2f) t = maxOf(t, o.bottom) else b = minOf(b, o.top)
            }
        }
        if (r - l < 80f) { l = 0f; r = w }
        if (b - t < 80f) { t = 0f; b = h }
        val freeW = (r - l - 2 * pad).coerceAtLeast(1f).toInt()
        val freeH = (b - t - 2 * pad).coerceAtLeast(1f).toInt()
        // Turned, the card's own width runs along the free height.
        val card = measurables.first().measure(
            androidx.compose.ui.unit.Constraints(maxWidth = if (turned) freeH else freeW, maxHeight = if (turned) freeW else freeH)
        )
        val cx = (l + r) / 2f
        val cy = (t + b) / 2f
        layout(constraints.maxWidth, constraints.maxHeight) {
            val x = (cx - card.width / 2f).toInt()
            val y = (cy - card.height / 2f).toInt()
            if (turned) card.placeWithLayer(x, y) { rotationZ = turn } else card.place(x, y)
        }
    }
}

@Composable
private fun EditHintCard() {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.widthIn(max = 320.dp),
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.surfaceContainerLow.copy(alpha = 0.90f),
        contentColor = colorScheme.onSurface,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.25f)),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                text = tr("ARRANGE THE SCREEN"),
                color = colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.1.sp
            )
            listOf(
                "Tap a key" to "move it between the row above the picture and Fn",
                "Hold and drag" to "change its place in its row",
                "−  /  +" to "hide it / show it again (options, values, lenses)",
                "RESET" to "this mode as it came",
                "DONE" to "finish; Photo, Video and NIGHT each keep their own"
            ).forEach { (what, does) ->
                Row {
                    Text(
                        text = tr(what),
                        color = colorScheme.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        // A fixed column with room after it: longer words (Portuguese "Toque numa tecla") wrap instead of
                        // running into the text beside them.
                        modifier = Modifier.width(112.dp).padding(end = 8.dp)
                    )
                    Text(
                        text = tr(does),
                        color = colorScheme.onSurface,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}
