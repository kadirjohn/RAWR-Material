package com.rawr.camera.ui

import com.rawr.camera.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rawr.camera.video.FrontPip

/**
 * Rawr 17U fork: the FRONT button beside the record button (Settings > Video > Front camera): OFF -> PIP -> DUAL,
 * styled as an M3 Expressive morphing capture toggle matching [LookSheetButton] and [PhotoLookToggles].
 */
@Composable
internal fun FrontPipButton(locked: Boolean, frontMain: Boolean = false, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    remember { FrontPip.load(context) }
    if (!FrontPip.buttonEnabled) return
    val rawVideo = com.rawr.camera.video.VideoCodecSettings.codec == com.rawr.camera.video.VideoCodecSettings.Codec.Raw
    val mode = FrontPip.mode
    val on = mode != FrontPip.Mode.Off && !rawVideo
    // Not with the front camera as the main one: it cannot also be the box.
    val enabled = !locked && !rawVideo && !frontMain
    val caption = tr(
        when {
            rawVideo -> "Front"
            mode == FrontPip.Mode.Off -> "Front"
            else -> mode.label
        }
    )
    val description = "Front camera in the video: ${when {
        rawVideo -> "not in RAW video"
        frontMain -> "not with the front lens"
        else -> mode.label
    }}." + if (enabled) " Tap to change." else ""
    ExpressiveCaptureToggleButton(
        icon = if (mode == FrontPip.Mode.Dual) DualPipIcon else PipWindowIcon,
        caption = caption,
        active = on,
        enabled = enabled,
        testTag = "capture_front_pip_button",
        contentDescription = description,
        onClick = { FrontPip.cycle(context) },
        modifier = modifier
    )
}

/** Picture-in-picture frame icon for FrontPip OFF/PIP states. */
private val PipWindowIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "FrontPipWindow",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(
            "M19,11h-8v6h8v-6zM23,19L23,4.98C23,3.88 22.1,3 21,3L3,3c-1.1,0 -2,0.88 -2,1.98L1,19c0,1.1 0.9,2 2,2h18c1.1,0 2,-0.9 2,-2zM21,19.02L3,19.02L3,4.97h18v14.05z"
        ),
        fill = SolidColor(Color.Black)
    ).build()
}

/** Side-by-side split view icon for FrontPip DUAL state. */
private val DualPipIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "FrontPipDual",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(
            "M3,5v14c0,1.1 0.89,2 2,2h6L11,3L5,3c-1.11,0 -2,0.9 -2,2zM13,3v18h6c1.1,0 2,-0.9 2,-2L21,5c0,-1.1 -0.9,-2 -2,-2h-6z"
        ),
        fill = SolidColor(Color.Black)
    ).build()
}
