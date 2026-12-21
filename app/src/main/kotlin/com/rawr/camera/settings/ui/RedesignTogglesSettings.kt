package com.rawr.camera.settings.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.i18n.tr
import com.rawr.camera.settings.architecture.OpenSection
import com.rawr.camera.settings.architecture.SettingsDispatch
import com.rawr.camera.settings.model.RedesignControlSettings
import com.rawr.camera.settings.model.SettingsSection
import com.rawr.camera.ui.ApplyWindowPeakRefreshRate
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.Tune
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class CameraControlGestureDemo {
    VerticalScrub,
    HorizontalSlider
}

@Composable
internal fun RedesignTogglesSettings(dispatch: SettingsDispatch) {
    val context = LocalContext.current
    LaunchedEffect(context) { RedesignControlSettings.load(context) }
    SettingsPageContainer(testTag = SettingsTestTags.sectionRoot("RedesignToggles")) {
        SettingsGroup {
            SettingsRow(
                title = "Camera controls",
                value = "Vertical quick scrub & horizontal quick slider",
                leadingIcon = Icons.Rounded.Tune,
                testTag = SettingsTestTags.row("RedesignToggles", "camera_controls"),
                onClick = { dispatch.invoke(OpenSection(SettingsSection.RedesignCameraControls)) }
            )
            SettingDivider()
            SettingsSwitchRow(
                title = "Preview layout switcher",
                value = "Compact ‹ STD / MIN / CLSC / ORIG › pill at the top-left of the preview. Hold to open Layout settings.",
                checked = RedesignControlSettings.previewLookSwitcher,
                testTag = SettingsTestTags.row("RedesignToggles", "preview_look_switcher"),
                onCheckedChange = { RedesignControlSettings.updatePreviewLookSwitcher(it) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RedesignCameraControlsSettings() {
    val context = LocalContext.current
    LaunchedEffect(context) { RedesignControlSettings.load(context) }
    var activeDemo by remember { mutableStateOf<CameraControlGestureDemo?>(null) }

    SettingsPageContainer(testTag = SettingsTestTags.sectionRoot("RedesignCameraControls")) {
        SettingsGroup(title = "Camera controls") {
            SettingsSwitchRow(
                title = "Vertical swipe quick scrub",
                value = "Swipe up or down on a control tile for the floating slot wheel",
                checked = RedesignControlSettings.verticalSwipeQuickScrub,
                testTag = SettingsTestTags.row("RedesignCameraControls", "vertical_swipe"),
                onInfoClick = { activeDemo = CameraControlGestureDemo.VerticalScrub },
                onCheckedChange = { RedesignControlSettings.updateVerticalSwipeQuickScrub(it) }
            )
            SettingDivider()
            SettingsSwitchRow(
                title = "Horizontal swipe quick slider",
                value = "Swipe left or right on a control tile to open the slider until release",
                checked = RedesignControlSettings.horizontalSwipeQuickSlider,
                testTag = SettingsTestTags.row("RedesignCameraControls", "horizontal_swipe"),
                onInfoClick = { activeDemo = CameraControlGestureDemo.HorizontalSlider },
                onCheckedChange = { RedesignControlSettings.updateHorizontalSwipeQuickSlider(it) }
            )
        }
    }

    val demo = activeDemo
    if (demo != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeDemo = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            ApplyWindowPeakRefreshRate()
            CameraControlGestureDemoSheetContent(
                demo = demo,
                onDismiss = { activeDemo = null }
            )
        }
    }
}

@Composable
private fun CameraControlGestureDemoSheetContent(
    demo: CameraControlGestureDemo,
    onDismiss: () -> Unit
) {
    val title = when (demo) {
        CameraControlGestureDemo.VerticalScrub -> "Vertical swipe quick scrub"
        CameraControlGestureDemo.HorizontalSlider -> "Horizontal swipe quick slider"
    }
    val summary = when (demo) {
        CameraControlGestureDemo.VerticalScrub ->
            "Touch any camera control (ISO, Shutter, EV, WB, AF) and swipe up or down to scrub live with the floating wheel. Release to lock in the value."
        CameraControlGestureDemo.HorizontalSlider ->
            "Touch a camera control and swipe left or right to pop open the horizontal slider in one fluid motion. Release your finger and the slider closes automatically."
    }
    val steps = when (demo) {
        CameraControlGestureDemo.VerticalScrub -> listOf(
            "1. Touch tile" to "Press ISO, Shutter, EV, WB or AF",
            "2. Swipe up / down" to "Floating wheel rolls smoothly",
            "3. Release" to "Value stays applied, HUD hides"
        )
        CameraControlGestureDemo.HorizontalSlider -> listOf(
            "1. Touch tile" to "Press ISO, Shutter, EV, WB or AF",
            "2. Swipe left / right" to "Horizontal slider opens & scrubs",
            "3. Release" to "Slider closes immediately"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("redesign_gesture_sheet_${demo.name}")
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Text(
                    text = tr("Camera controls · Gesture guide"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
            Text(
                text = tr(title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = tr(summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        CameraGestureMockupCard(demo = demo)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            steps.forEach { (stepTitle, stepBody) ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = tr(stepTitle),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = tr(stepBody),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }

        Text(
            text = tr("Tip: Single tap still opens the manual slider persistently until you dismiss it."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Button(
            onClick = onDismiss,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("redesign_gesture_sheet_dismiss")
        ) {
            Text(tr("Got it"), fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CameraGestureMockupCard(demo: CameraControlGestureDemo) {
    val transition = rememberInfiniteTransition(label = "gestureMockupCycle")
    // 0.00..0.12: touch down, 0.12..0.76: active swipe, 0.76..1.00: finger released (overlay closes)
    val cycle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gesturePhase"
    )
    val touching = cycle in 0.06f..0.78f
    val dragging = cycle in 0.14f..0.76f
    val swipeNorm = if (dragging) {
        val t = ((cycle - 0.14f) / 0.62f).coerceIn(0f, 1f)
        sin(t * 2f * PI.toFloat())
    } else {
        0f
    }
    val overlayAlpha = when {
        cycle < 0.14f -> 0f
        cycle < 0.22f -> (cycle - 0.14f) / 0.08f
        cycle <= 0.74f -> 1f
        cycle <= 0.82f -> 1f - (cycle - 0.74f) / 0.08f
        else -> 0f
    }.coerceIn(0f, 1f)

    val evValues = listOf("-0.7", "-0.3", "+0.0", "+0.3", "+0.7")
    val evPos = (2f + swipeNorm * 1.4f).coerceIn(0f, evValues.lastIndex.toFloat())
    val evIndex = evPos.roundToInt().coerceIn(0, evValues.lastIndex)
    val evText = evValues[evIndex]
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF0A0A0C),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .32f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(238.dp)
            .testTag("redesign_gesture_mockup_${demo.name}")
    ) {
        Box(Modifier.fillMaxSize()) {
            // Subtle simulated camera viewfinder scene with rule-of-thirds grid.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(166.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF1A1B20), Color(0xFF101114), Color(0xFF0A0A0C))
                        )
                    )
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val gridColor = Color.White.copy(alpha = .08f)
                    drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), 1f)
                    drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), 1f)
                    drawLine(gridColor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1f)
                }

                // Active gesture status badge in top-left of mockup.
                Surface(
                    shape = CircleShape,
                    color = if (dragging) primaryContainer else Color(0xFF202024),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Text(
                        text = tr(
                            when {
                                dragging && demo == CameraControlGestureDemo.VerticalScrub -> "Swiping up / down"
                                dragging && demo == CameraControlGestureDemo.HorizontalSlider -> "Swiping left / right"
                                touching -> "Touching EV"
                                else -> "Finger released"
                            }
                        ),
                        color = if (dragging) onPrimaryContainer else Color.White.copy(alpha = .74f),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (demo == CameraControlGestureDemo.VerticalScrub) {
                    // Miniature clean Squircle Slot-Wheel HUD.
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xFF252327),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = .12f)),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .width(132.dp)
                            .alpha(overlayAlpha)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Surface(shape = CircleShape, color = Color(0xFF333036)) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(Modifier.size(5.dp).background(accent, CircleShape))
                                    Text("EV", color = Color.White.copy(alpha = .78f), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            val prevLabel = evValues.getOrNull(evIndex - 1).orEmpty()
                            val nextLabel = evValues.getOrNull(evIndex + 1).orEmpty()
                            Text(
                                prevLabel.ifEmpty { " " },
                                color = Color.White.copy(alpha = .40f),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF353239),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(width = 3.dp, height = 12.dp).background(accent, CircleShape))
                                    Text(
                                        evText,
                                        color = Color.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Text(
                                nextLabel.ifEmpty { " " },
                                color = Color.White.copy(alpha = .40f),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                        }
                    }
                } else {
                    // Miniature Horizontal SliderBar anchored right above the bottom deck.
                    Surface(
                        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                        color = Color(0xFF1A191D),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(66.dp)
                            .alpha(overlayAlpha)
                            .offset { IntOffset(0, ((1f - overlayAlpha) * 18.dp.toPx()).roundToInt()) }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("EV", color = Color.White.copy(alpha = .66f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                Surface(shape = CircleShape, color = primaryContainer) {
                                    Text(
                                        evText,
                                        color = onPrimaryContainer,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Canvas(
                                Modifier
                                    .fillMaxWidth()
                                    .height(22.dp)
                            ) {
                                val cy = size.height / 2f
                                val trackH = 8.dp.toPx()
                                val cx = size.width / 2f
                                drawRoundRect(
                                    color = Color(0xFF2D2B31),
                                    topLeft = Offset(0f, cy - trackH / 2f),
                                    size = Size(size.width, trackH),
                                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                                )
                                drawRoundRect(
                                    color = accent.copy(alpha = .92f),
                                    topLeft = Offset(0f, cy - trackH / 2f),
                                    size = Size((cx - 5.dp.toPx()).coerceAtLeast(0f), trackH),
                                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                                )
                                val stepPx = 18.dp.toPx()
                                val shiftPx = -swipeNorm * stepPx * 1.4f
                                for (k in -6..6) {
                                    val x = cx + k * stepPx + shiftPx
                                    if (x !in 6f..(size.width - 6f) || abs(x - cx) < 7.dp.toPx()) continue
                                    val major = k % 2 == 0
                                    drawCircle(
                                        color = if (x < cx) onAccent.copy(alpha = if (major) .9f else .45f)
                                        else Color.White.copy(alpha = if (major) .72f else .32f),
                                        radius = if (major) 2.dp.toPx() else 1.1.dp.toPx(),
                                        center = Offset(x, cy)
                                    )
                                }
                                val needleW = 4.dp.toPx()
                                val needleH = 18.dp.toPx()
                                drawRoundRect(
                                    color = accent,
                                    topLeft = Offset(cx - needleW / 2f, cy - needleH / 2f),
                                    size = Size(needleW, needleH),
                                    cornerRadius = CornerRadius(needleW / 2f, needleW / 2f)
                                )
                            }
                        }
                    }
                }
            }

            // Simulated bottom camera exposure deck.
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = Color(0xFF161518),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(72.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF212024),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MockExposureCell("ISO", "400", highlighted = false, modifier = Modifier.weight(1f))
                            MockExposureCell("Shutter", "1/125", highlighted = false, modifier = Modifier.weight(1f))
                            MockExposureCell("EV", evText, highlighted = touching, modifier = Modifier.weight(1f))
                            MockExposureCell("WB", "5500K", highlighted = false, modifier = Modifier.weight(1.1f))
                            MockExposureCell("AF", "1.4m", highlighted = false, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Animated finger touch indicator showing the exact swipe axis over the EV cell.
            val fingerOffsetX = if (demo == CameraControlGestureDemo.HorizontalSlider) swipeNorm * 58f else 0f
            val fingerOffsetY = if (demo == CameraControlGestureDemo.VerticalScrub) -swipeNorm * 40f else 0f
            val fingerAlpha = if (touching) 1f else 0.25f
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
                    .offset {
                        IntOffset(
                            (fingerOffsetX.dp.toPx()).roundToInt(),
                            (fingerOffsetY.dp.toPx()).roundToInt()
                        )
                    }
                    .size(26.dp)
                    .alpha(fingerAlpha)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = .32f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(12.dp)
                        .background(Color.White.copy(alpha = .94f), CircleShape)
                )
            }
        }
    }
}

@Composable
private fun MockExposureCell(
    label: String,
    value: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (highlighted) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val labelColor = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else Color.White.copy(alpha = .56f)
    val valueColor = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else Color.White.copy(alpha = .90f)
    Column(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(label, color = labelColor, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(value, color = valueColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
