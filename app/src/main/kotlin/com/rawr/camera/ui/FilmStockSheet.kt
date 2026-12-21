package com.rawr.camera.ui

import com.rawr.camera.i18n.tr
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.model.FilmSimQuickState
import com.rawr.camera.settings.architecture.SetFilmSimDiscreteValue
import com.rawr.camera.settings.architecture.withDiscrete
import com.rawr.camera.settings.model.FilmSimDiscreteField
import com.rawr.camera.settings.model.FilmSimLook
import com.rawr.camera.settings.model.FilmSimNumericParameter
import com.rawr.camera.settings.model.FilmSimSpecs
import com.rawr.camera.settings.model.FilmStocks
import com.rawr.camera.settings.model.FilmFactoryPresets
import kotlin.math.abs

/*
 * Rawr 17U fork: the film picker as cards, after the film browser of the fork's own Klipp Lab (utalpt/klipp,
 * FilmBrowser17u). One row of tabs (presets, the stock groups, print paper, filter, grain, halation) over one row
 * of cards, so most of the viewfinder stays clear. Tap a card to use it; hold it to see it on the live viewfinder
 * while the finger is down (the settings do not change) - the sheet fades out meanwhile so the whole frame shows.
 * The cards show names for now; previews of the current frame through each card come later.
 */

/** A change to the look: what a card does when tapped (kept) or held (preview only). */
typealias LookEdit = (FilmSimLook) -> FilmSimLook

/**
 * Rawr 17U fork: a held card - its change to the look and how the viewfinder shows it: [FilmCompareMode.SPLIT]
 * (the card on the right half), [FilmCompareMode.FULL] (whole viewfinder, halation) or [FilmCompareMode.LOUPE]
 * (grain: the middle of the frame enlarged to about the photo's pixel size).
 */
class HeldLook(val edit: LookEdit, val mode: Int)

object FilmCompareMode {
    const val SPLIT = 0
    const val FULL = 1
    const val LOUPE = 2
}

private class Card(
    val key: String,
    val top: String,
    val name: String,
    val edit: LookEdit,
    val selected: Boolean,
    /** A preset: tapping selects the preset (the settings keep its id), holding shows its look. */
    val presetId: String? = null
)

/** The sheet's tabs; [quickGroup] names the PARAMS quick-card group shown above the sheet for the tab. */
internal enum class FilmSheetTab(val label: String, val quickGroup: String?) {
    Presets("PRESETS", null), Negative("NEGATIVE", "EXPOSURE"), Cinema("CINEMA", "EXPOSURE"),
    Slide("SLIDE", "EXPOSURE"), Bw("B&W", "EXPOSURE"), Paper("PAPER", "EXPOSURE"), Filter("FILTER", "DIFFUSION"),
    Grain("GRAIN", "GRAIN"), Halation("HALATION", "HALATION")
}

private typealias Tab = FilmSheetTab

// Positions in FilmStocks.films (the native profile order).
private val NegativeFilms = listOf(2, 1, 3, 4, 5, 0, 6, 7, 13, 14, 15, 20, 21, 22, 23, 24)
private val CinemaFilms = listOf(8, 9, 10, 11, 12)
private val SlideFilms = listOf(16, 17, 25, 18, 19)
// Rawr 17U fork: black-and-white films from FLX Film Lab, by maker.
private val BwFilms = listOf(26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44)

private fun filmBrand(i: Int): String = when (i) {
    13, 14, 15, 18, 19, 38, 39 -> "FUJIFILM"
    20, 21, 22 -> "KONICA"
    23, 24, 40, 41, 42 -> "AGFA"
    43, 44 -> "POLAROID"
    in 31..37 -> "ILFORD"
    else -> "KODAK"
}

private fun paperBrand(i: Int): String = when (i) {
    5 -> "FUJIFILM"
    8, 9 -> "ILFORD"
    else -> "KODAK"
}

/**
 * Rawr 17U fork: what the viewfinder shows while a card is held, for [FilmCompareOverlay]: the look in use on the
 * left half and the held card on the right (the split falls on the middle of the screen, measured on the 17U), the
 * held card over the whole viewfinder (halation), or the grain loupe (the middle of the frame enlarged).
 */
internal data class FilmCompareHold(val current: String, val held: String, val mode: Int)

internal object FilmCompareOverlayState {
    var hold by mutableStateOf<FilmCompareHold?>(null)
}

/** Rawr 17U fork: the divider and the two names over the viewfinder while a film-sheet card is held. */
@Composable
internal fun FilmCompareOverlay(modifier: Modifier) {
    val current = FilmCompareOverlayState.hold
    var last by remember { mutableStateOf<FilmCompareHold?>(null) }
    if (current != null) last = current
    val hold = last ?: return
    androidx.compose.animation.AnimatedVisibility(
        visible = current != null, modifier = modifier,
        enter = androidx.compose.animation.fadeIn(tween(110)),
        exit = androidx.compose.animation.fadeOut(tween(110))
    ) {
        Box(Modifier.fillMaxSize()) {
            if (hold.mode == FilmCompareMode.SPLIT) {
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .fillMaxHeight()
                        .width(2.dp)
                        .background(Color.White.copy(alpha = .85f))
                )
                Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = 10.dp)) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { CompareLabel(hold.current) }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { CompareLabel(hold.held) }
                }
            } else {
                val label = if (hold.mode == FilmCompareMode.LOUPE) "${hold.held} · grain loupe ×4" else hold.held
                Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp)) { CompareLabel(label) }
            }
        }
    }
}

@Composable
private fun CompareLabel(text: String) {
    Text(
        text,
        color = Color.White,
        fontFamily = CaptureMono,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = ViewfinderTextStyle,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = .6f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

private fun stockEdit(field: FilmSimDiscreteField, index: Int): LookEdit =
    { it.withDiscrete(SetFilmSimDiscreteValue(field, index)) }

internal fun filmSheetTabOf(film: Int): FilmSheetTab = when (film) {
    in CinemaFilms -> Tab.Cinema
    in SlideFilms -> Tab.Slide
    in BwFilms -> Tab.Bw
    else -> Tab.Negative
}

// Filter strengths as on the glass (1/8 to 2), grain and halation in three steps.
private val FilterStrengths = listOf(0.125f to "1/8", 0.25f to "1/4", 0.5f to "1/2", 1f to "1", 2f to "2")
private val GrainSteps = listOf(0.5f to "Light", 1f to "Medium", 2f to "Strong")
// Halation shows only around bright lights; 1 is the stock default, so the steps go up from there (max 4).
private val HalationSteps = listOf(1f to "Low", 2f to "Medium", 4f to "High")

/** Rawr 17U fork: whether the capture screen is in Video, where the film leaves some effects out. */
internal object FilmVideoLimits {
    var video by mutableStateOf(false)
    const val HALATION_NOTE = "Not in video: halation is too heavy to run on every frame. Photos keep it."
    const val SCANNER_NOTE = "Not in video: the scanner is too heavy to run on every frame. Photos keep it."
    const val PRINT_DIFFUSION_NOTE = "Not in video: print diffusion is too heavy to run on every frame. Photos keep it."
    const val PHOTO_ONLY = "Photo only"
    const val LOG_NOTICE = "FILM is not recorded with LOG or HDR on. This video keeps the LOG / HDR picture."
    const val DCP_NOTICE = "FILM is not recorded with a lens DCP profile. This video keeps the DCP colour."
    const val FPS_NOTICE = "FILM is not recorded above 30 fps. This video keeps the picture without the film."
}

/** Long-press help for the sheet's tabs. */
private fun tabHelp(tab: FilmSheetTab): String = when (tab) {
    FilmSheetTab.Presets -> "Presets: saved film looks (stock, paper and settings). Tap a card to use one; hold it to see it on the viewfinder."
    FilmSheetTab.Negative -> "Negative film: colour negative stocks, printed on the paper chosen in PAPER. Tap to use, hold to see it on the viewfinder."
    FilmSheetTab.Cinema -> "Cinema film: Kodak motion picture negatives - Vision3 daylight (D) and tungsten (T), and Verita - printed on the paper chosen in PAPER."
    FilmSheetTab.Slide -> "Slide film: reversal stocks, scanned directly with no print, so PAPER goes away while one is in use."
    FilmSheetTab.Bw -> "Black-and-white film, printed on a black-and-white paper (Multigrade RC), chosen on its own. Polaroid 553 and Polapan Pro 100 are instant prints, with no paper. Tap to use, hold to see it on the viewfinder."
    FilmSheetTab.Paper -> "Print paper: the paper the negative is printed on; it sets the print's contrast and colour. 2383 and 2393 are cinema print films; Multigrade RC and FB are black-and-white papers, 2302 a black-and-white print film."
    FilmSheetTab.Filter -> "Filter: a diffusion filter in front of the lens, a glow around the highlights. Pick the filter, then its strength from 1/8 to 2, as on the glass."
    FilmSheetTab.Grain -> "Grain: the film's grain over the picture. Light, medium or strong; amount and size in the settings above."
    FilmSheetTab.Halation -> "Halation: the red glow of light bouncing back through the film base around bright lights. Best seen on lamps, the sun or reflections; a flat scene shows little."
}

/** Long-press help for the settings shown above the sheet (the PARAMS quick-card keys). */
internal fun filmSheetSettingHelp(key: String): String? = when (key) {
    "GrainEnabled" -> "Grain: film grain on or off."
    "HalationEnabled" -> "Halation: the red glow around bright lights, on or off."
    "CameraDiffusionEnabled" -> "Camera filter: the diffusion filter in front of the lens, on or off (its type is in the FILTER cards)."
    "PrintDiffusionEnabled" -> "Print diffusion: a soft glow added at the print stage, on or off."
    "CameraUvEnabled" -> "UV filter: cuts ultraviolet before the film."
    "CameraIrEnabled" -> "IR filter: cuts infrared before the film."
    else -> runCatching { FilmSimNumericParameter.valueOf(key) }.getOrNull()?.let { parameter ->
        val spec = FilmSimSpecs.forParameter(parameter)
        "${spec.label}: ${spec.supportingText}. Drag up/down to adjust; double-tap resets."
    }
}

private fun near(a: Float, b: Float) = abs(a - b) < 0.02f

private fun cardsFor(tab: Tab, quick: FilmSimQuickState): List<Card> {
    val film = quick.discretes["Film"]?.selectedIndex ?: -1
    val paper = quick.discretes["Paper"]?.selectedIndex ?: -1
    fun films(list: List<Int>) = list.map { i ->
        Card("film$i", filmBrand(i), FilmStocks.films.getOrElse(i) { "?" },
            stockEdit(FilmSimDiscreteField.Film, i), i == film)
    }
    return when (tab) {
        Tab.Presets -> quick.presets.mapNotNull { p ->
            val look = quick.presetLooks[p.id] ?: return@mapNotNull null
            Card("preset:${p.id}", "PRESET", p.label, { look }, p.id == quick.selectedPresetId, presetId = p.id)
        }
        Tab.Negative -> films(NegativeFilms)
        Tab.Cinema -> films(CinemaFilms)
        Tab.Slide -> films(SlideFilms)
        Tab.Bw -> films(BwFilms)
        Tab.Paper -> FilmStocks.papers.mapIndexed { i, name ->
            Card("paper$i", paperBrand(i), name, stockEdit(FilmSimDiscreteField.Paper, i), i == paper)
        }
        Tab.Filter -> {
            val on = quick.flags["CameraDiffusionEnabled"]?.enabled == true
            val family = quick.discretes["CameraDiffusionFamily"]?.selectedIndex ?: -1
            val strength = quick.params["CameraDiffusionStrength"]?.value ?: 0.5f
            listOf(Card("filter:none", "FILTER", "None", { it.copy(cameraDiffusionEnabled = false) }, !on)) +
                FilmStocks.diffusionFamilies.mapIndexed { i, name ->
                    Card("filter:$i", "FILTER", name,
                        { it.copy(cameraDiffusionEnabled = true, cameraDiffusionFamily = i) }, on && family == i)
                } +
                FilterStrengths.map { (value, label) ->
                    Card("strength:$label", "STRENGTH", label,
                        { it.copy(cameraDiffusionEnabled = true, cameraDiffusionStrength = value) },
                        on && near(strength, value))
                }
        }
        Tab.Grain -> {
            val on = quick.flags["GrainEnabled"]?.enabled == true
            val amount = quick.params["GrainAmount"]?.value ?: 1f
            listOf(Card("grain:off", "GRAIN", "Off", { it.copy(grainEnabled = false) }, !on)) +
                GrainSteps.map { (value, label) ->
                    Card("grain:$label", "GRAIN", label,
                        { it.copy(grainEnabled = true, grainAmount = value) }, on && near(amount, value))
                }
        }
        Tab.Halation -> {
            val on = quick.flags["HalationEnabled"]?.enabled == true
            val amount = quick.params["HalationAmount"]?.value ?: 1f
            listOf(Card("hal:off", "HALATION", "Off", { it.copy(halationEnabled = false) }, !on)) +
                HalationSteps.map { (value, label) ->
                    Card("hal:$label", "HALATION", label,
                        { it.copy(halationEnabled = true, halationAmount = value) }, on && near(amount, value))
                }
        }
    }
}

/**
 * The film sheet in place of FILM and PARAMS: the PARAMS quick-card group of the open tab above the tabs and
 * cards. The whole panel fades out while a card is held, so the whole viewfinder shows it.
 */
@Composable
internal fun FilmSheetPanel(
    quick: FilmSimQuickState,
    onClose: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onApply: (LookEdit) -> Unit,
    onHold: (HeldLook?) -> Unit,
    /** The PARAMS quick card limited to one group (by its label), or nothing for a tab without one. */
    groupCard: @Composable (String) -> Unit,
    /** Rawr 17U fork: opens ALL PARAMS (every film parameter); null hides the chip. */
    onAllParams: (() -> Unit)? = null,
    /** Rawr 17U fork: picks a Rawr photo whose film look becomes a preset; null hides "+ FROM PHOTO". */
    onImportPhoto: (() -> Unit)? = null,
    /** Rawr 17U fork: with the look engine on (#230), the LOOKS chip switches to the look library; null hides it. */
    onLooks: (() -> Unit)? = null
) {
    val film = quick.discretes["Film"]?.selectedIndex ?: -1
    var tab by remember { mutableStateOf(filmSheetTabOf(film)) }
    // A slide film has no paper: leave the paper tab if it goes away.
    if (tab == FilmSheetTab.Paper && film in FilmStocks.positiveFilmIndices) tab = filmSheetTabOf(film)
    var holding by remember { mutableStateOf(false) }
    val panelAlpha by animateFloatAsState(if (holding) 0f else 1f, tween(120), label = "filmPanelAlpha")
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (LocalLookPanel.current) Modifier else Modifier.padding(horizontal = CaptureDimens.CompactParamRowEdgeInset).padding(bottom = CaptureDimens.ControlGap))
            .alpha(panelAlpha),
        verticalArrangement = Arrangement.spacedBy(CaptureDimens.ControlGap)
    ) {
        FilmStockSheet(
            groupLabel = tab.quickGroup,
            groupContent = { tab.quickGroup?.let { groupCard(it) } },
            quick = quick,
            tab = tab,
            onTab = { tab = it },
            onClose = onClose,
            onAllParams = onAllParams,
            onImportPhoto = onImportPhoto,
            onLooks = onLooks,
            onSelectPreset = onSelectPreset,
            onApply = onApply,
            onHold = { edit ->
                holding = edit != null
                onHold(edit)
            }
        )
    }
}

@Composable
internal fun FilmStockSheet(
    quick: FilmSimQuickState,
    tab: FilmSheetTab,
    onTab: (FilmSheetTab) -> Unit,
    onClose: () -> Unit,
    onSelectPreset: (String) -> Unit,
    /** Keep a change to the look. */
    onApply: (LookEdit) -> Unit,
    /** Show a change on the viewfinder only while a card is held; null on release. */
    onHold: (HeldLook?) -> Unit,
    modifier: Modifier = Modifier,
    /** Rawr 17U fork: opens ALL PARAMS; null hides the chip. */
    onAllParams: (() -> Unit)? = null,
    /** Rawr 17U fork: the PRESETS tab ends with "+ FROM PHOTO", which calls this; null hides it. */
    onImportPhoto: (() -> Unit)? = null,
    /**
     * Rawr 17U fork, U5: the tab's PARAMS group behind a chip of this name, shown in the cards' row ([groupContent])
     * instead of above the sheet; null: no chip.
     */
    groupLabel: String? = null,
    groupContent: (@Composable () -> Unit)? = null,
    /** Rawr 17U fork: the LOOKS chip (look engine on, #230); null hides it. */
    onLooks: (() -> Unit)? = null
) {
    var showGroup by remember(tab) { mutableStateOf(false) }
    val showHelp = rememberControlHelp()
    val film = quick.discretes["Film"]?.selectedIndex ?: -1
    val tabs = Tab.entries.filter { it != Tab.Paper || film !in FilmStocks.positiveFilmIndices }
    // Reset: back to the preset in use (its saved look), or to Rawr's default look when no preset is in use. The look
    // it replaced is kept for a few seconds, while the chip reads UNDO.
    val resetTarget = quick.selectedPresetId?.let { quick.presetLooks[it] } ?: FilmFactoryPresets.baseLook
    var undoLook by remember { mutableStateOf<FilmSimLook?>(null) }
    LaunchedEffect(undoLook) { if (undoLook != null) { kotlinx.coroutines.delay(5000); undoLook = null } }
    LookPanel(modifier.testTag("film_stock_sheet")) {
        LookPanelHeader("Film", "Close Film", "film_sheet_close", onClose) {
            // Rawr 17U fork: with the look engine on (#230) a film look is one of the looks: back to the library.
            if (onLooks != null) {
                LookSheetHeaderButton(
                    label = "Looks",
                    tag = "film_sheet_looks",
                    onClick = onLooks
                )
            }
            val undo = undoLook
            LookSheetHeaderButton(
                label = if (undo != null) "Undo" else "Reset",
                tag = "film_sheet_reset",
                onClick = {
                    if (undo != null) {
                        onApply { undo }
                        undoLook = null
                    } else {
                        onApply { current ->
                            if (current != resetTarget) undoLook = current
                            resetTarget
                        }
                    }
                }
            )
            if (onAllParams != null) {
                LookSheetHeaderButton(
                    label = "All params",
                    tag = "film_sheet_all_params",
                    onClick = onAllParams
                )
            }
        }
        LookPanelChipTabs(
            tabs = tabs.map { it.name },
            selectedTab = tab.name,
            tagFor = { "film_sheet_tab:$it" },
            labelFor = { name ->
                when (val t = tabs.firstOrNull { it.name == name }) {
                    FilmSheetTab.Bw -> "B&W"
                    null -> name
                    else -> t.label.lowercase().replaceFirstChar { it.uppercase() }
                }
            },
            onSelect = { name ->
                tabs.firstOrNull { it.name == name }?.let(onTab)
            }
        )
        if (groupLabel != null && groupContent != null) {
            LookPanelAction(
                label = tr("Settings") + if (showGroup) " ▴" else " ▾",
                tag = "film_sheet_group",
                modifier = Modifier.padding(start = 8.dp),
                onHelp = { showHelp("$groupLabel: this tab's settings, in place of the cards. Tap again for the cards.") },
                onClick = { showGroup = !showGroup }
            )
        }
        // a hold cut short (sheet closed mid-hold) leaves no labels behind and ends the compare
        val endHold by rememberUpdatedState(onHold)
        DisposableEffect(Unit) {
            onDispose {
                if (FilmCompareOverlayState.hold != null) {
                    FilmCompareOverlayState.hold = null
                    endHold(null)
                }
            }
        }
        if (showGroup && groupContent != null) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) { groupContent() }
            return@LookPanel
        }
        // Rawr 17U fork: halation is not part of the film in video (FilmSimLook.forVideo).
        if (FilmVideoLimits.video && tab == FilmSheetTab.Halation) {
            Text(
                tr(FilmVideoLimits.HALATION_NOTE),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)
            )
            return@LookPanel
        }
        val cards = cardsFor(tab, quick)
        val start = cards.indexOfFirst { it.selected }.coerceAtLeast(0)
        // A list state per tab, so each tab opens at its selected card.
        val list = remember(tab) { LazyListState((start - 1).coerceAtLeast(0)) }
        LazyRow(
            state = list,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(cards.size, key = { cards[it].key }) { i ->
                val card = cards[i]
                CardView(
                    card,
                    onTap = {
                        val preset = card.presetId
                        if (preset != null) onSelectPreset(preset) else onApply(card.edit)
                    },
                    onHold = { down ->
                        val mode = when (tab) {
                            FilmSheetTab.Grain -> FilmCompareMode.LOUPE
                            FilmSheetTab.Halation -> FilmCompareMode.FULL
                            else -> FilmCompareMode.SPLIT
                        }
                        FilmCompareOverlayState.hold = if (down) FilmCompareHold(
                            // the tab's card in use, else the stock in use (e.g. a cinema card held over a Portra)
                            current = cards.firstOrNull { it.selected }?.name ?: FilmStocks.films.getOrNull(film) ?: "In use",
                            held = card.name,
                            mode = mode
                        ) else null
                        onHold(if (down) HeldLook(card.edit, mode) else null)
                    }
                )
            }
            if (tab == FilmSheetTab.Presets && onImportPhoto != null) item(key = "import_photo") {
                LookPanelAction(
                    "Import from photo", "film_sheet_import_photo", onClick = onImportPhoto,
                    onHelp = { showHelp("Pick a Rawr JPEG or DNG to save its film look as a preset.") }
                )
            }
        }
    }
}

@Composable
private fun CardView(card: Card, onTap: () -> Unit, onHold: (Boolean) -> Unit) {
    val haptics = LocalCaptureHaptics.current
    val hold by rememberUpdatedState(onHold)
    val source = remember { MutableInteractionSource() }
    var comparing by remember { mutableStateOf(false) }
    LaunchedEffect(source) {
        source.interactions.collect { interaction ->
            if (comparing && (interaction is PressInteraction.Release || interaction is PressInteraction.Cancel)) {
                comparing = false
                hold(false)
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { if (comparing) hold(false) }
    }
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .testTag("film_card:${card.key}")
            .clip(shape)
            .combinedClickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                role = Role.RadioButton,
                onLongClickLabel = tr("Preview film look"),
                onLongClick = {
                    haptics.longPress()
                    comparing = true
                    hold(true)
                },
                onClick = { haptics.selection(); onTap() }
            )
            .semantics { selected = card.selected }
    ) {
        LookPanelChoiceLabel(card.name, card.top, card.selected)
    }
}
