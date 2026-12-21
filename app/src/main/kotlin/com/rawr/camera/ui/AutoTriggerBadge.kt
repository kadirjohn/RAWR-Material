package com.rawr.camera.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.i18n.tr

/** Rawr 17U fork: AUTO TRIGGER's badge on the viewfinder while it is armed (null = not armed). */
internal object AutoTriggerBadgeState {
    var label by mutableStateOf<String?>(null)
    var shots by mutableStateOf(0)
}

@Composable
internal fun AutoTriggerBadge(modifier: Modifier) {
    val label = AutoTriggerBadgeState.label
    val shots = AutoTriggerBadgeState.shots
    var shownLabel by remember { mutableStateOf("") }
    if (label != null) shownLabel = label
    Box(modifier) {
        AnimatedVisibility(
            visible = label != null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
            enter = fadeIn(tween(160)) + scaleIn(snappySpring(), initialScale = 0.88f),
            exit = fadeOut(tween(120)) + scaleOut(snappySpring(), targetScale = 0.90f)
        ) {
            val colorScheme = MaterialTheme.colorScheme
            val haptics = LocalCaptureHaptics.current
            val pulseTransition = rememberInfiniteTransition(label = "autoTriggerDot")
            val dotAlpha by pulseTransition.animateFloat(
                initialValue = 0.45f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(700),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "autoTriggerDotAlpha"
            )
            val dotScale by pulseTransition.animateFloat(
                initialValue = 0.82f,
                targetValue = 1.12f,
                animationSpec = infiniteRepeatable(
                    animation = tween(700),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "autoTriggerDotScale"
            )
            Surface(
                modifier = Modifier
                    .testTag("auto_trigger_badge")
                    // A tap on the badge turns AUTO TRIGGER off.
                    .captureClickable(shape = CircleShape, pressedScale = 0.92f) {
                        haptics.selection()
                        AutoTriggerControl.onSet(0)
                    },
                shape = CircleShape,
                color = colorScheme.primaryContainer.copy(alpha = 0.94f),
                contentColor = colorScheme.onPrimaryContainer,
                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
                tonalElevation = 4.dp,
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .graphicsLayer {
                                alpha = dotAlpha
                                scaleX = dotScale
                                scaleY = dotScale
                            }
                            .background(colorScheme.primary, CircleShape)
                    )
                    Text(
                        text = if (shots > 0) "${tr(shownLabel)} · $shots" else tr(shownLabel),
                        color = colorScheme.onPrimaryContainer,
                        fontFamily = CaptureMono,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1
                    )
                }
            }
        }
    }
}
