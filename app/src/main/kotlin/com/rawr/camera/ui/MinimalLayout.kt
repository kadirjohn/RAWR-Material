package com.rawr.camera.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Rawr 17U fork, Minimal capture screen (Paulo, Dec 8; idea from iG0Lka_ru on Rawr Discussion (Telegram)): the row above the picture
 * is a drawer. This handle takes its place: a tap or a pull down shows the row over the picture's top, a tap or a push
 * up hides it again. The handle sits above the picture, so a swipe down on the picture's top third still opens the
 * viewfinder top sheet. Opening Fn closes the drawer.
 */
@Composable
internal fun MinimalTopHandle() {
    val haptics = LocalCaptureHaptics.current
    val colorScheme = MaterialTheme.colorScheme
    val open = DockLayout.topOpen
    LaunchedEffect(DockLayout.fnOpen) { if (DockLayout.fnOpen) DockLayout.topOpen = false }
    var drag by remember { mutableFloatStateOf(0f) }
    val pillWidth by animateDpAsState(
        targetValue = if (open) 48.dp else 36.dp,
        animationSpec = expressiveSpatialSpring(),
        label = "minimalHandleWidth"
    )
    val pillColor by animateColorAsState(
        targetValue = if (open) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
        animationSpec = captureColorSpec(),
        label = "minimalHandleColor"
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(22.dp)
            .background(colorScheme.background)
            .testTag("minimal_top_handle")
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        val shouldOpen = drag > 16.dp.toPx()
                        val shouldClose = drag < -16.dp.toPx()
                        if (shouldOpen != shouldClose && DockLayout.topOpen != shouldOpen) {
                            haptics.selection()
                            DockLayout.topOpen = shouldOpen
                        }
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        drag += amount
                    }
                )
            }
            .captureClickable(shape = RoundedCornerShape(11.dp), pressedScale = 0.96f) {
                haptics.selection()
                DockLayout.topOpen = !DockLayout.topOpen
            }
            .semantics { contentDescription = if (open) "Hide the options" else "Show the options" },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(width = pillWidth, height = 4.dp)
                .background(pillColor, CircleShape)
        )
    }
}
