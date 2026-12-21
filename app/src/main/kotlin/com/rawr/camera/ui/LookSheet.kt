package com.rawr.camera.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.rawr.camera.settings.SettingsActivity
import com.rawr.camera.settings.model.SettingsSection
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.outlined.Tune

/**
 * Rawr 17U fork: the LOOK button next to the shutter and the sheet it opens over the bottom of the viewfinder, so the
 * viewfinder itself stays clean (the LOOK and PARAMS chips were on it). The sheet is the film sheet while Film is on
 * (photo), else the look sheet (TonemapStrip.kt, [LookSheetPanel]): profiles as swipeable cards and the PARAMS
 * groups as tabs. The button sits in the capture controls and the sheet in the viewfinder strip, so the open state
 * and the button's label live here.
 */
/**
 * Rawr 17U fork, capture screen U5: with the values under the picture (ValuesBelowPicture), the FILM and LOOK sheets
 * open where the value tiles and the lens row are, never over a 4:3 picture: the tiles and the lens row give way
 * while one is open, and the sheet keeps to their room (the PARAMS groups take the cards' row instead of sitting
 * above the sheet). [lensRowPx] is the lens row's room as CaptureControls measures it.
 */
internal object PanelPlace {
    var below by mutableStateOf(false)
    var lensRowPx by mutableStateOf(0)
    /** U6: inside the panel beside the picture (phone held sideways, about 216 dp across): the narrow arrangement. */
    var sideways by mutableStateOf(false)
    /** Rawr 17U fork: held sideways with "Keep the bottom layout in landscape": the controls stay below, labels turn. */
    var keptLandscape by mutableStateOf(false)
    /** Rawr 17U fork: recording with the controls hidden (CaptureLayout): the scopes drop to the picture's corner. */
    var cleanRecording by mutableStateOf(false)
    /** Rawr 17U fork: top edge of the side panel in window pixels (held sideways). */
    var sideTopPx by mutableStateOf(0)
}

/** Rawr 17U fork: smoothly turns a control's content upright when the bottom layout is kept held sideways (PanelPlace). */
@Composable
internal fun Modifier.uprightWhenKept(): Modifier =
    uprightInLandscape(if (PanelPlace.keptLandscape) com.rawr.camera.model.Orientation.Landscape else com.rawr.camera.model.Orientation.Portrait)

/** Same as [uprightWhenKept], while also swapping layout bounds so rotated icon+caption stacks never overlap neighbours. */
@Composable
internal fun Modifier.uprightPanelWhenKept(): Modifier =
    uprightPanelInLandscape(if (PanelPlace.keptLandscape) com.rawr.camera.model.Orientation.Landscape else com.rawr.camera.model.Orientation.Portrait)

internal object LookSheetState {
    var open by mutableStateOf(false)

    /** Name of the look (or film preset) in use, as the sheet host last saw it. */
    var label by mutableStateOf("RAWR NTRL")

    /** The look's parameters differ from its defaults (the dot on the button). */
    var modified by mutableStateOf(false)

    /** Film is the render owner: a long press opens the film settings instead of the Look page. */
    var film by mutableStateOf(false)
}

/**
 * The look name on the button's two lines: the first word above, the rest below ("RAWR NTRL", "AgX Punchy",
 * "Kodak Double-X"); a one-word name is a single line. The button keeps its size: a long line ends in "…".
 */
internal fun lookButtonLines(name: String): Pair<String, String?> {
    val trimmed = name.trim().ifEmpty { "LOOK" }
    val space = trimmed.indexOf(' ')
    if (space < 0) return trimmed to null
    return trimmed.substring(0, space) to trimmed.substring(space + 1).trim()
}

@Composable
internal fun LookSheetButton(modifier: Modifier = Modifier) {
    val open = LookSheetState.open
    val context = LocalContext.current
    val caption = LookSheetState.label.trim().ifEmpty { "Look" }
    ExpressiveCaptureToggleButton(
        icon = Icons.Outlined.Tune,
        caption = caption,
        active = open,
        modifiedDot = LookSheetState.modified,
        testTag = "capture_look_sheet_button",
        contentDescription = "Look ${LookSheetState.label}" +
            (if (LookSheetState.modified) ", changed" else "") +
            (if (open) ". Tap to close the look sheet." else ". Tap to choose the look and its parameters.") +
            " Long press for settings.",
        onClick = { LookSheetState.open = !open },
        onLongClickLabel = "Look settings",
        onLongClick = {
            val section = if (LookSheetState.film) SettingsSection.FilmSim else SettingsSection.LookHub
            context.startActivity(SettingsActivity.openIntent(context, section))
        },
        modifier = modifier
    )
}
