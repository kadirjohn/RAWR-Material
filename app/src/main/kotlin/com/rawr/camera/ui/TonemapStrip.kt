package com.rawr.camera.ui

import com.rawr.camera.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.architecture.ScrubRenderExposure
import com.rawr.camera.architecture.ScrubTone
import com.rawr.camera.architecture.SetAgxControl
import com.rawr.camera.architecture.SetRenderExposureTenths
import com.rawr.camera.model.AGX_STRIP_EXPOSURE_KEY
import com.rawr.camera.model.LOOK_STRIP_EXPOSURE_KEY
import com.rawr.camera.model.agxStripState
import com.rawr.camera.model.applyLookStrip
import com.rawr.camera.model.applyLookStripFlag
import com.rawr.camera.model.lookStripState
import com.rawr.camera.settings.SettingsActivity
import com.rawr.camera.settings.model.AgxCatalog
import com.rawr.camera.settings.model.SettingsSection
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.RenderProfileQuickState
import com.rawr.camera.model.TonemapCatalog
import com.rawr.camera.model.TonemapParam
import com.rawr.camera.model.renderExposureTenthsOf
import kotlin.math.roundToInt

/**
 * Regular-tonemap (Film Sim OFF) companion to [FilmStrip].
 *
 * Surfaced identically: a collapsed profile/PARAMS header, a profile picker,
 * and a single PARAMS row exposing every [TonemapCatalog] tone slider. The
 * catalog owns the parameter set, order, labels and defaults, so this file
 * only presents them.
 */
private enum class TonemapStripMode { Collapsed, Profiles, Params, Adv }

@Composable
internal fun TonemapStrip(
    profiles: RenderProfileQuickState,
    state: CaptureUiState,
    onSelectProfile: (com.rawr.camera.model.RenderProfileSelection) -> Unit,
    dispatch: CaptureDispatch,
    modifier: Modifier = Modifier
) {
    var mode by remember(profiles.log) { mutableStateOf(TonemapStripMode.Collapsed) }
    val profileLabel = profiles.options.firstOrNull { it.id == profiles.selectedId }?.label ?: "RAWR NTRL"
    // Render exposure counts too: the manual-mode EV button edits it from capture.
    val modified = !profiles.log && (state.renderExposureTenths != 0 ||
        TonemapCatalog.tone.any { !TonemapCatalog.isDefault(state, requireNotNull(it.param)) } ||
        profiles.agx?.modified == true)
    // AgX: PARAMS opens a quick card; ADV › opens darktable's sections (RANGE, CURVE, LOOK, PRIM) as grids.
    var agxSection by remember { mutableStateOf<String?>(null) }
    var agxSubsection by remember { mutableStateOf<String?>(null) }
    Column(
        modifier.testTag(CaptureTestTags.TONEMAP_STRIP),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val agx = profiles.agx
        val agxQuick = agx?.let { agxStripState(it, state.renderExposureTenths, profileLabel) }
        val agxSectionState = agxQuick?.let { q -> q.sections.firstOrNull { it.key == agxSection } ?: q.sections.first() }
        val agxSubsectionState = agxSectionState?.let { sec ->
            sec.subsections.firstOrNull { it.key == agxSubsection } ?: sec.subsections.first()
        }
        TonemapFixedRow(
            mode = mode,
            profiles = profiles,
            state = state,
            profileLabel = profileLabel,
            modified = modified,
            paramsInline = agx == null,
            dispatch = dispatch,
            onSelectProfile = onSelectProfile,
            // LOOK and PARAMS never move: tapping one opens its content on the left, tapping it again closes.
            // From the AgX ADV editor, PARAMS closes too.
            onToggle = { target ->
                mode = if (mode == target || (target == TonemapStripMode.Params && mode == TonemapStripMode.Adv)) {
                    TonemapStripMode.Collapsed
                } else target
            },
            // AgX: PARAMS opens a quick card (the controls changed per scene); ADV › opens the full editor.
            card = if (agxQuick == null) null else when (mode) {
                TonemapStripMode.Params -> { _: Dp ->
                    FilmQuickCard(
                        quick = agxQuick,
                        onScrubParam = { key, value -> dispatchAgx(dispatch, key, value) },
                        onResetParam = { key -> dispatchAgx(dispatch, key, null) },
                        onToggleFlag = { _, _ -> },
                        onAdvanced = { mode = TonemapStripMode.Adv },
                        groups = AgxQuickGroups,
                        tagPrefix = "agx",
                        advDescription = "All AgX parameters",
                        helpFor = ::agxHelp
                    )
                }
                TonemapStripMode.Adv -> { cardWidth: Dp ->
                    FilmAdvCard(
                        quick = agxQuick,
                        sectionKey = agxSectionState?.key,
                        subsectionKey = agxSubsectionState?.key,
                        cardWidth = cardWidth,
                        onSection = {
                            agxSection = it
                            agxSubsection = null
                        },
                        onSubsection = { agxSubsection = it },
                        onBackToQuick = { mode = TonemapStripMode.Params },
                        sectionTag = { "capture_agx_section_$it" },
                        subsectionTag = { sec, sub -> "capture_agx_subsection_${sec}_$sub" },
                        backTag = "agx_adv_back"
                    )
                }
                else -> null
            },
            inlineRow = if (agxQuick != null && mode == TonemapStripMode.Adv && agxSubsectionState != null) {
                { widths ->
                    FilmNumericRow(
                        quick = agxQuick,
                        items = agxSubsectionState.items,
                        widths = widths,
                        onScrubParam = { key, value -> dispatchAgx(dispatch, key, value) },
                        onResetParam = { key -> dispatchAgx(dispatch, key, null) },
                        modifier = Modifier.fillMaxSize().testTag(CaptureTestTags.TONEMAP_STRIP_PARAMS),
                        helpFor = ::agxHelp
                    )
                }
            } else null
        )
    }
}

/**
 * The exposure row's five columns: the open content (profiles, or the tone sliders) on the first four and
 * PARAMS over AF, with LOOK one row higher above PARAMS (hidden while PARAMS is open). The open button is
 * outlined in the accent colour.
 */
@Composable
private fun TonemapFixedRow(
    mode: TonemapStripMode,
    profiles: RenderProfileQuickState,
    state: CaptureUiState,
    profileLabel: String,
    modified: Boolean,
    paramsInline: Boolean,
    dispatch: CaptureDispatch,
    onSelectProfile: (com.rawr.camera.model.RenderProfileSelection) -> Unit,
    onToggle: (TonemapStripMode) -> Unit,
    /** Card above LOOK (AgX quick card or ADV grids), given the four right columns' width. */
    card: (@Composable (Dp) -> Unit)? = null,
    /** Content of the four columns beside PARAMS when it is not the inline tone row (AgX ADV). */
    inlineRow: (@Composable (List<Dp>) -> Unit)? = null
) {
    val haptics = LocalCaptureHaptics.current
    val showHelp = rememberControlHelp()
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = CaptureDimens.CompactParamRowEdgeInset)
            .padding(bottom = CaptureDimens.ControlGap)
    ) {
        val widths = paramsCellWidths(maxWidth)
        val gap = CaptureDimens.ControlGap
        // LOOK sits above PARAMS (the old MTR/AE/HL rail slot), so the open content gets the first four columns.
        val contentWidth = widths[0] + widths[1] + widths[2] + widths[3] + gap * 3
        val sliderWidths = widths.subList(0, 4)
        val gapPx = with(LocalDensity.current) { gap.toPx() }
        val lookOpen = mode == TonemapStripMode.Profiles
        val paramsOpen = mode == TonemapStripMode.Params || mode == TonemapStripMode.Adv
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
        // LOOK open: a grid of the looks above the LOOK button (tap picks one and closes the grid).
        if (lookOpen) {
            val gridWidth = widths[1] + widths[2] + widths[3] + widths[4] + gap * 3
            val cellWidth = (gridWidth - gap * 2) / 3
            Column(
                Modifier
                    .width(gridWidth)
                    .flatSheet()
                    .padding(gap),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                profiles.options.chunked(3).forEach { rowOptions ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        rowOptions.forEach { option ->
                            val isSelected = option.id == profiles.selectedId
                            Box(
                                Modifier
                                    .width(cellWidth)
                                    .height(CaptureDimens.CompactParamRowHeight)
                                    .viewfinderChip(active = isSelected)
                                    .testTag(CaptureTestTags.renderProfile(option.id.key))
                                    .captureClickable(shape = CaptureTextRippleShape, enabled = !profiles.locked) {
                                        haptics.selection()
                                        onSelectProfile(option.id)
                                        onToggle(TonemapStripMode.Profiles)
                                    }.semantics {
                                        contentDescription = "Render profile ${option.label}" +
                                            if (isSelected) ", active" else ""
                                        role = Role.RadioButton
                                        selected = isSelected
                                    }.padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    option.label,
                                    color = if (isSelected) CaptureColors.Accent
                                        else Color.White.copy(alpha = if (option.enabled) .85f else .3f),
                                    fontFamily = CaptureMono,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    style = ViewfinderTextStyle,
                                    modifier = Modifier.marqueeIfLong()
                                )
                            }
                        }
                    }
                }
            }
        }
        card?.let { content ->
            val cardWidth = widths[1] + widths[2] + widths[3] + widths[4] + gap * 3
            Box(Modifier.width(cardWidth)) { content(cardWidth) }
        }
        // LOOK over PARAMS, visible in every state.
        run {
                Box(
                    Modifier
                        .width(widths[4])
                        .height(StripDimens.ParamRowHeight)
                        .testTag(CaptureTestTags.TONEMAP_STRIP_PROFILE)
                        .captureCombinedClickable(
                            shape = CaptureTextRippleShape,
                            onLongClickLabel = "Explain",
                            onLongClick = {
                                showHelp(
                                    "Look: the render profile (tone curve and colour) used for the JPEG and preview. " +
                                        "A dot means its parameters were changed. Tap to pick another."
                                )
                            }
                        ) {
                            haptics.selection()
                            onToggle(TonemapStripMode.Profiles)
                        }.semantics {
                            contentDescription = "Render profile $profileLabel. " +
                                if (lookOpen) "Tap to close." else "Tap to choose profile."
                            onClick {
                                haptics.selection()
                                onToggle(TonemapStripMode.Profiles)
                                true
                            }
                        }
                        .viewfinderChip(active = lookOpen),
                    contentAlignment = Alignment.Center
                ) {
                    StripTwoLineItem(
                        valueText = if (modified) "$profileLabel •" else profileLabel,
                        valueColor = if (modified) CaptureColors.AccentSoft else Color.White.copy(alpha = .95f),
                        labelText = "LOOK"
                    )
                }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .width(contentWidth)
                    .height(StripDimens.ParamRowHeight),
                contentAlignment = Alignment.CenterEnd
            ) {
                if (paramsOpen && inlineRow != null) {
                    inlineRow(sliderWidths)
                } else if (paramsOpen && paramsInline) {
                    LazyRow(
                        Modifier
                            .fillMaxSize()
                            .testTag(CaptureTestTags.TONEMAP_STRIP_PARAMS),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        itemsIndexed(TonemapCatalog.all, key = { _, item -> item.jsonKey }) { index, descriptor ->
                            // Divider where the controls move to another stage of the render, drawn in the gap.
                            val startsGroup = index > 0 && TonemapCatalog.all[index - 1].group != descriptor.group
                            val cellModifier = Modifier
                                .width(sliderWidths[index % sliderWidths.size])
                                .then(
                                    if (startsGroup) {
                                        Modifier.drawBehind {
                                            drawLine(
                                                Color.White.copy(alpha = .35f),
                                                Offset(-gapPx / 2f, size.height * .25f),
                                                Offset(-gapPx / 2f, size.height * .75f),
                                                strokeWidth = 1.dp.toPx()
                                            )
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                            if (descriptor.param == null) {
                                RenderExposureParamItem(descriptor, state, dispatch, cellModifier)
                            } else {
                                TonemapParamItem(descriptor, state, dispatch, cellModifier)
                            }
                        }
                    }
                }
            }
            if (!profiles.log) {
                StripParamsEntry(
                    { onToggle(TonemapStripMode.Params) },
                    Modifier.width(widths[4]).height(StripDimens.ParamRowHeight),
                    active = paramsOpen
                )
            } else {
                Box(Modifier.width(widths[4]))
            }
        }
        }
    }
}

@Composable
private fun TonemapParamItem(
    descriptor: TonemapParam,
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier
) {
    val parameter = requireNotNull(descriptor.param)
    val committed = TonemapCatalog.valueOf(state, parameter)
    val latestCommitted by rememberUpdatedState(committed)
    // Single source for the ScrubTone delta base. Re-seeded only at drag
    // start (mirrors ToneScrubSurface): re-seeding on every committed change
    // would reset the base mid-drag when the async persist/sync round-trip
    // lands, inflating/duplicating steps under fast scrub.
    var gesture by remember(descriptor.jsonKey) { mutableIntStateOf(committed) }

    StripNumericItem(
        key = descriptor.jsonKey,
        shortLabel = descriptor.shortLabel,
        value = committed.toFloat(),
        display = signedTone(committed),
        isDefault = committed == descriptor.defaultValue.roundToInt(),
        defaultValue = descriptor.defaultValue,
        min = descriptor.minimum,
        max = descriptor.maximum,
        step = descriptor.step,
        decimals = descriptor.decimals,
        modifier = modifier,
        testTag = CaptureTestTags.tonemapParam(descriptor.jsonKey),
        onDragStarted = { gesture = latestCommitted },
        onScrub = { nextFloat ->
            val next = nextFloat.roundToInt().coerceIn(descriptor.minimum.roundToInt(), descriptor.maximum.roundToInt())
            val delta = next - gesture
            if (delta != 0) {
                gesture = next
                dispatch(ScrubTone(parameter, delta))
            }
        },
        onReset = {
            val current = latestCommitted
            gesture = descriptor.defaultValue.roundToInt()
            if (current != descriptor.defaultValue.roundToInt()) {
                dispatch(ScrubTone(parameter, descriptor.defaultValue.roundToInt() - current))
            }
        },
        format = { signedTone(it.roundToInt()) }
    )
}

/** Render exposure cell: same 0.1 EV state the full-Manual EV button scrubs. */
@Composable
private fun RenderExposureParamItem(
    descriptor: TonemapParam,
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier
) {
    val committed = state.renderExposureTenths
    val latestCommitted by rememberUpdatedState(committed)
    // Delta base re-seeded only at drag start (see TonemapParamItem).
    var gesture by remember(descriptor.jsonKey) { mutableIntStateOf(committed) }

    StripNumericItem(
        key = descriptor.jsonKey,
        shortLabel = descriptor.shortLabel,
        value = committed / 10f,
        display = renderExposureLabel(committed),
        isDefault = committed == 0,
        defaultValue = descriptor.defaultValue,
        min = descriptor.minimum,
        max = descriptor.maximum,
        step = descriptor.step,
        decimals = descriptor.decimals,
        modifier = modifier,
        testTag = CaptureTestTags.tonemapParam(descriptor.jsonKey),
        onDragStarted = { gesture = latestCommitted },
        onScrub = { nextEv ->
            val next = renderExposureTenthsOf(nextEv)
            if (next != gesture) {
                dispatch(ScrubRenderExposure(next - gesture))
                gesture = next
            }
        },
        onReset = {
            val current = latestCommitted
            gesture = 0
            if (current != 0) dispatch(ScrubRenderExposure(-current))
        },
        format = { renderExposureLabel(renderExposureTenthsOf(it)) }
    )
}

/** AgX PARAMS quick card: range, curve and look controls people change per scene; ADV › has the rest. */
private val AgxQuickGroups: List<Pair<String, List<FilmQuickEntry>>> = listOf(
    "RANGE" to listOf(
        FilmQuickEntry.Num(AGX_STRIP_EXPOSURE_KEY, "EV"),
        FilmQuickEntry.Num("whiteEv", "WHITE"),
        FilmQuickEntry.Num("blackEv", "BLACK")
    ),
    "CURVE" to listOf(
        FilmQuickEntry.Num("contrast", "CONTR"),
        FilmQuickEntry.Num("toePower", "TOE"),
        FilmQuickEntry.Num("shoulderPower", "SHLDR")
    ),
    "LOOK" to listOf(
        FilmQuickEntry.Num("lookSlope", "SLOPE"),
        FilmQuickEntry.Num("lookSaturation", "SAT"),
        FilmQuickEntry.Advanced
    )
)

/** Long-press explanation of each AgX strip control (darktable's AgX meanings), "Title: body". */
private fun agxHelp(key: String): String? {
    val tail = " Drag up/down to adjust; double-tap resets."
    val text = when (key) {
        AGX_STRIP_EXPOSURE_KEY -> "Exposure: brightens or darkens the render before the AgX curve. The RAW is untouched."
        "whiteEv" -> "White: how many stops above mid-grey become pure white. Higher keeps more highlight detail but flattens the image."
        "blackEv" -> "Black: how many stops below mid-grey become pure black. More negative keeps more shadow detail; closer to 0 deepens blacks."
        "contrast" -> "Contrast: steepness of the curve around the pivot. Higher gives punchier midtones."
        "toePower" -> "Toe: shape of the shadow roll-off into black. Higher makes the shadows fall off more abruptly."
        "shoulderPower" -> "Shoulder: shape of the highlight roll-off into white. Higher makes the highlights compress more abruptly."
        "pivotEv" -> "Pivot: the tone (stops from mid-grey) where contrast is anchored. Move it to centre contrast on darker or brighter tones."
        "pivotOutput" -> "Pivot output: how bright the pivot tone is rendered. Raise it to brighten the midtones."
        "shoulderStart" -> "Shoulder start: where the highlight roll-off begins. Lower starts compressing highlights earlier."
        "toeStart" -> "Toe start: where the shadow roll-off begins. Lower starts compressing shadows earlier."
        "targetWhite" -> "Target white: output level of the white point. Below 100% gives softer, matte highlights."
        "targetBlack" -> "Target black: output level of the black point. Above 0 lifts the blacks for a faded look."
        "gamma" -> "Gamma: gamma of the curve's output. Changes the overall midtone brightness; usually left as is."
        "lookSlope" -> "Slope: gain applied after the curve (like CDL slope). Higher brightens and adds contrast."
        "lookLift" -> "Lift: raises or lowers the shadows after the curve (like CDL offset)."
        "lookBrightness" -> "Brightness: power applied after the curve. Above 1 brightens the midtones."
        "lookSaturation" -> "Saturation: overall colour intensity after the curve."
        "preserveHue" -> "Preserve hue: how much original hues are kept through the curve. 100% keeps them; lower lets bright colours drift toward white, like film."
        "purity" -> "Purity: master saturation restored after the curve, for all primaries."
        "rotationReversal" -> "Reverse: master undo of the primary rotations after the curve."
        else -> null
    } ?: agxPrimaryHelp(key) ?: return null
    return text + tail
}

private fun agxPrimaryHelp(key: String): String? {
    val colour = listOf("red", "green", "blue").firstOrNull { key.startsWith(it) } ?: return null
    val name = colour.replaceFirstChar { it.uppercase() }
    val short = name.first()
    return when (key.removePrefix(colour)) {
        "Attenuation" -> "$short ATT: pulls the $colour primary toward white before the curve, so bright, saturated ${colour}s desaturate smoothly instead of clipping."
        "Rotation" -> "$short ROT: rotates the hue of the $colour primary before the curve, shifting how ${colour}s render."
        "Purity" -> "$short PUR: restores $colour saturation after the curve."
        "ReverseRotation" -> "$short REV: undoes the $colour hue rotation after the curve."
        else -> null
    }
}

/** AgX strip edits: the RANGE exposure cell is render exposure, every other key an AgX control. */
private fun dispatchAgx(dispatch: CaptureDispatch, key: String, value: Float?) {
    if (key == AGX_STRIP_EXPOSURE_KEY) {
        dispatch(SetRenderExposureTenths(value?.let { renderExposureTenthsOf(it) } ?: 0))
        return
    }
    val spec = AgxCatalog.byJsonKey(key) ?: return
    dispatch(SetAgxControl(spec.parameter, value?.let(spec::clamp)))
}

private fun signedTone(value: Int): String = if (value >= 0) "+$value" else "$value"

/**
 * Rawr 17U fork: the look sheet opened by the LOOK button next to the shutter ([LookSheetState]), in the film sheet's
 * format (FilmStockSheet.kt): a row of chips - close, RESET/UNDO, LOOKS and the PARAMS groups - over the looks as
 * swipeable cards. A PARAMS group opens its controls in a card above the sheet: the tone controls by stage (TONE,
 * COLOUR, OUTPUT), or the AgX quick groups (RANGE, CURVE, LOOK) with ADV for every AgX parameter. It reuses Ed's
 * controls ([TonemapParamItem], [RenderExposureParamItem], [FilmQuickCard], [FilmAdvCard]); only the layout is new.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LookSheetPanel(
    profiles: RenderProfileQuickState,
    state: CaptureUiState,
    onSelectProfile: (com.rawr.camera.model.RenderProfileSelection) -> Unit,
    dispatch: CaptureDispatch,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalCaptureHaptics.current
    val context = LocalContext.current
    // Rawr 17U fork: with the look engine on (#230) the sheet picks from the Rextone look library.
    val engineLooks = profiles.look != null
    val profileLabel = if (engineLooks) profiles.looks.firstOrNull { it.id == profiles.activeLookId }?.name ?: "RAWR NTRL"
        else profiles.options.firstOrNull { it.id == profiles.selectedId }?.label ?: "RAWR NTRL"
    val lookQuick = profiles.look?.let { lookStripState(it, state.renderExposureTenths, profileLabel, profiles.savedLook) }
    val agxQuick = if (engineLooks) null else profiles.agx?.let { agxStripState(it, state.renderExposureTenths, profileLabel) }
    val paramTabs: List<String> = when {
        profiles.log -> emptyList()
        lookQuick != null -> lookQuick.sections.map { it.label }
        agxQuick != null -> AgxQuickGroups.map { it.first } + LOOK_SHEET_ADV
        else -> LookToneTabs.map { it.first }
    }
    var tab by remember { mutableStateOf(LOOK_SHEET_LOOKS) }
    if (tab != LOOK_SHEET_LOOKS && tab !in paramTabs) tab = LOOK_SHEET_LOOKS
    var agxSection by remember { mutableStateOf<String?>(null) }
    var agxSubsection by remember { mutableStateOf<String?>(null) }
    val modified = if (engineLooks) {
        profiles.lookModified || state.renderExposureTenths != 0
    } else {
        !profiles.log && (state.renderExposureTenths != 0 ||
            TonemapCatalog.tone.any { !TonemapCatalog.isDefault(state, requireNotNull(it.param)) } ||
            profiles.agx?.modified == true)
    }
    fun openRextone(builtIn: Boolean, name: String) {
        if (builtIn) {
            onSelectProfile(com.rawr.camera.model.RenderProfileSelection.SaveLookAsNew("$name copy"))
        }
        context.startActivity(SettingsActivity.openIntent(context, SettingsSection.Rextone))
    }
    // RESET: every tone control (and the AgX controls of an AgX look) back to its default; the values it replaced are
    // kept for 5 seconds, while the chip reads UNDO.
    var undo by remember { mutableStateOf<LookSnapshot?>(null) }
    LaunchedEffect(undo) {
        if (undo != null) {
            kotlinx.coroutines.delay(5000)
            undo = null
        }
    }
    LookModalBottomSheet(
        onDismiss = onClose,
        modifier = modifier.testTag(CaptureTestTags.TONEMAP_STRIP),
        onBackIntercept = {
            if (tab != LOOK_SHEET_LOOKS) {
                tab = LOOK_SHEET_LOOKS
                true
            } else {
                false
            }
        }
    ) { dismissAnimated ->
        LookPanelHeader("Looks", "Close Looks", "look_sheet_close", dismissAnimated) {
            if (engineLooks) {
                if (profiles.lookDiscarded) {
                    LookSheetHeaderButton(
                        label = "Undo",
                        tag = "look_sheet_reset",
                        onClick = {
                            onSelectProfile(com.rawr.camera.model.RenderProfileSelection.UndoLookDiscard)
                        }
                    )
                } else if (modified) {
                    LookSheetHeaderButton(
                        label = "Revert",
                        tag = "look_sheet_reset",
                        onClick = {
                            onSelectProfile(com.rawr.camera.model.RenderProfileSelection.RevertLook)
                            if (state.renderExposureTenths != 0) dispatch(SetRenderExposureTenths(0))
                        }
                    )
                }
                LookSheetHeaderButton(
                    label = "Rextone",
                    tag = "look_sheet_rextone",
                    onClick = { openRextone(profiles.lookBuiltIn, profileLabel) }
                )
            } else {
                val pending = undo
                if (modified || pending != null) {
                    LookSheetHeaderButton(
                        label = if (pending != null) "Undo" else "Reset",
                        tag = "look_sheet_reset",
                        onClick = {
                            if (pending != null) {
                                pending.restore(dispatch)
                                undo = null
                            } else {
                                undo = LookSnapshot.of(state, agxQuick)
                                resetLook(state, agxQuick, dispatch)
                            }
                        }
                    )
                }
            }
        }
        val tabs = listOf(LOOK_SHEET_LOOKS) + paramTabs
        LookPanelChipTabs(
            tabs = tabs,
            selectedTab = tab,
            tagFor = { "look_sheet_tab:$it" },
            labelFor = ::lookTabDisplayName,
            onSelect = { tab = it }
        )
        androidx.compose.animation.AnimatedContent(
            targetState = tab, transitionSpec = { capturePanelContentTransform() }, label = "look tab"
        ) { selectedTab ->
            val toneGroup = LookToneTabs.firstOrNull { it.first == selectedTab }
            when {
                selectedTab == LOOK_SHEET_LOOKS && engineLooks -> {
                    val looks = profiles.looks
                    val lookStart = looks.indexOfFirst { it.id == profiles.activeLookId }.coerceAtLeast(0)
                    val lookList = remember { androidx.compose.foundation.lazy.LazyListState((lookStart - 1).coerceAtLeast(0)) }
                    LazyRow(
                        state = lookList,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(looks.size, key = { "saved_look_${looks[it].id}" }) { i ->
                            val item = looks[i]
                            LookCard(
                                top = when {
                                    item.id == com.rawr.camera.settings.model.BuiltInLooks.AGX_RAWR_ID -> "AGX"
                                    item.builtIn -> "RAWR"
                                    item.film -> "FILM"
                                    else -> "LOOK"
                                },
                                name = item.name,
                                selected = item.id == profiles.activeLookId,
                                enabled = !profiles.locked,
                                tag = CaptureTestTags.renderProfile("saved_look_${item.id}"),
                                onLongClickLabel = "Edit in Rextone",
                                onLongClick = {
                                    haptics.longPress()
                                    onSelectProfile(com.rawr.camera.model.RenderProfileSelection.SavedLook(item.id))
                                    openRextone(item.builtIn, item.name)
                                }
                            ) {
                                haptics.selection()
                                onSelectProfile(com.rawr.camera.model.RenderProfileSelection.SavedLook(item.id))
                            }
                        }
                    }
                }
                selectedTab == LOOK_SHEET_LOOKS -> {
                    val options = profiles.options
                    val start = options.indexOfFirst { it.id == profiles.selectedId }.coerceAtLeast(0)
                    val list = remember { androidx.compose.foundation.lazy.LazyListState((start - 1).coerceAtLeast(0)) }
                    LazyRow(
                        state = list,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(options.size, key = { options[it].id.key }) { i ->
                            val option = options[i]
                            LookCard(
                                top = lookCardKind(option.id),
                                name = option.label,
                                selected = option.id == profiles.selectedId,
                                enabled = !profiles.locked,
                                dim = !option.enabled,
                                tag = CaptureTestTags.renderProfile(option.id.key)
                            ) {
                                haptics.selection()
                                onSelectProfile(option.id)
                            }
                        }
                    }
                }
                lookQuick != null && !profiles.log -> {
                    val look = profiles.look!!
                    val section = lookQuick.sections.firstOrNull { it.label == selectedTab }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState())
                            .testTag(CaptureTestTags.TONEMAP_STRIP_PARAMS)
                    ) {
                        section?.items?.forEach { item ->
                            when (item) {
                                is com.rawr.camera.model.FilmStripItem.Flag -> {
                                    val flag = lookQuick.flags[item.key] ?: return@forEach
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 6.dp)
                                            .testTag("look_engine_flag_${item.key}"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            tr(flag.shortLabel.lowercase().replaceFirstChar { it.uppercase() }),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Switch(
                                            checked = flag.enabled,
                                            onCheckedChange = { checked ->
                                                haptics.selection()
                                                onSelectProfile(
                                                    com.rawr.camera.model.RenderProfileSelection.Look(
                                                        applyLookStripFlag(look, item.key, checked)
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }
                                is com.rawr.camera.model.FilmStripItem.Numeric -> {
                                    lookQuick.params[item.key]?.let { param ->
                                        LookEngineParamSliderRow(
                                            key = item.key,
                                            param = param,
                                            look = look,
                                            savedLook = profiles.savedLook,
                                            onSelectProfile = onSelectProfile,
                                            dispatch = dispatch
                                        )
                                    }
                                }
                                is com.rawr.camera.model.FilmStripItem.Discrete -> Unit
                            }
                        }
                    }
                }
                toneGroup != null && agxQuick == null && !profiles.log -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState())
                            .testTag(CaptureTestTags.TONEMAP_STRIP_PARAMS)
                    ) {
                        toneGroup.second.forEach { descriptor ->
                            TonemapSliderRow(descriptor, state, dispatch)
                        }
                    }
                }
                agxQuick != null && selectedTab == LOOK_SHEET_ADV -> {
                    val section = agxQuick.sections.firstOrNull { it.key == agxSection } ?: agxQuick.sections.firstOrNull()
                    val subsection = section?.let { sec -> sec.subsections.firstOrNull { it.key == agxSubsection } ?: sec.subsections.firstOrNull() }
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        val cardWidth = maxWidth
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilmAdvCard(
                                quick = agxQuick,
                                sectionKey = section?.key,
                                subsectionKey = subsection?.key,
                                cardWidth = cardWidth,
                                onSection = {
                                    agxSection = it
                                    agxSubsection = null
                                },
                                onSubsection = { agxSubsection = it },
                                onBackToQuick = { tab = AgxQuickGroups.first().first },
                                sectionTag = { "capture_agx_section_$it" },
                                subsectionTag = { sec, sub -> "capture_agx_subsection_${sec}_$sub" },
                                backTag = "agx_adv_back",
                                standalone = false
                            )
                            if (subsection != null) {
                                subsection.items.filterIsInstance<com.rawr.camera.model.FilmStripItem.Numeric>().forEach { item ->
                                    agxQuick.params[item.key]?.let { param ->
                                        AgxParamSliderRow(item.key, param.shortLabel, param, dispatch)
                                    }
                                }
                            }
                        }
                    }
                }
                agxQuick != null -> {
                    val group = AgxQuickGroups.firstOrNull { it.first == selectedTab }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState())
                            .testTag(CaptureTestTags.TONEMAP_STRIP_PARAMS)
                    ) {
                        group?.second?.forEach { entry ->
                            when (entry) {
                                is FilmQuickEntry.Num -> {
                                    agxQuick.params[entry.key]?.let { param ->
                                        AgxParamSliderRow(entry.key, entry.label, param, dispatch)
                                    }
                                }
                                FilmQuickEntry.Advanced -> {
                                    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                                        OutlinedButton(
                                            onClick = { haptics.selection(); tab = LOOK_SHEET_ADV },
                                            modifier = Modifier.testTag("agx_quick_advanced")
                                        ) {
                                            Text(tr("All AgX parameters"))
                                        }
                                    }
                                }
                                is FilmQuickEntry.Flag -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun lookTabDisplayName(option: String): String = when (option) {
    LOOK_SHEET_LOOKS -> "Looks"
    "EXPOSURE" -> "Exposure"
    "LOCAL TONE" -> "Local tone"
    "DEHAZE" -> "Dehaze"
    "TONE" -> "Tone"
    "COLOUR" -> "Colour"
    "OUTPUT" -> "Output"
    "RANGE" -> "Range"
    "CURVE" -> "Curve"
    "LOOK" -> "Look"
    LOOK_SHEET_ADV -> "Advanced"
    else -> option.lowercase().replaceFirstChar { it.uppercase() }
}

@Composable
private fun LookEngineParamSliderRow(
    key: String,
    param: com.rawr.camera.model.FilmSimQuickParam,
    look: com.rawr.camera.settings.model.LookSettings,
    savedLook: com.rawr.camera.settings.model.LookSettings?,
    onSelectProfile: (com.rawr.camera.model.RenderProfileSelection) -> Unit,
    dispatch: CaptureDispatch
) {
    val haptics = LocalCaptureHaptics.current
    val step = param.step.takeIf { it > 0f } ?: .05f
    val intervals = ((param.maximum - param.minimum) / step).roundToInt()
    val steps = if (intervals in 2..120) intervals - 1 else 0
    val displayLabel = param.shortLabel.lowercase().replaceFirstChar { it.uppercase() }
    LookSheetSliderRow(
        label = displayLabel,
        valueLabel = param.displayValue,
        value = param.value,
        valueRange = param.minimum..param.maximum,
        steps = steps,
        modified = !param.isDefault,
        tag = "look_engine_param_$key",
        onValueChange = { raw ->
            val snapped = if (step > 0f) {
                (kotlin.math.round((raw - param.minimum) / step) * step + param.minimum)
                    .coerceIn(param.minimum, param.maximum)
            } else raw.coerceIn(param.minimum, param.maximum)
            if (kotlin.math.abs(snapped - param.value) > step * .25f) {
                haptics.sliderTick()
                if (key == LOOK_STRIP_EXPOSURE_KEY) {
                    dispatch(SetRenderExposureTenths(renderExposureTenthsOf(snapped)))
                } else {
                    onSelectProfile(
                        com.rawr.camera.model.RenderProfileSelection.Look(
                            applyLookStrip(look, key, snapped, savedLook)
                        )
                    )
                }
            }
        },
        onReset = {
            if (key == LOOK_STRIP_EXPOSURE_KEY) {
                dispatch(SetRenderExposureTenths(0))
            } else {
                onSelectProfile(
                    com.rawr.camera.model.RenderProfileSelection.Look(
                        applyLookStrip(look, key, null, savedLook)
                    )
                )
            }
        }
    )
}

@Composable
private fun TonemapSliderRow(
    descriptor: TonemapParam,
    state: CaptureUiState,
    dispatch: CaptureDispatch
) {
    val haptics = LocalCaptureHaptics.current
    if (descriptor.param == null) {
        val committed = state.renderExposureTenths
        val currentEv = committed / 10f
        LookSheetSliderRow(
            label = descriptor.longLabel,
            valueLabel = renderExposureLabel(committed),
            value = currentEv,
            valueRange = descriptor.minimum..descriptor.maximum,
            steps = (((descriptor.maximum - descriptor.minimum) / descriptor.step).roundToInt() - 1).coerceAtLeast(0),
            modified = committed != 0,
            tag = CaptureTestTags.tonemapParam(descriptor.jsonKey),
            onValueChange = { nextEv ->
                val nextTenths = renderExposureTenthsOf(nextEv)
                if (nextTenths != committed) {
                    haptics.sliderTick()
                    dispatch(ScrubRenderExposure(nextTenths - committed))
                }
            },
            onReset = {
                if (committed != 0) dispatch(ScrubRenderExposure(-committed))
            }
        )
    } else {
        val parameter = descriptor.param
        val committed = TonemapCatalog.valueOf(state, parameter)
        val defaultInt = descriptor.defaultValue.roundToInt()
        LookSheetSliderRow(
            label = descriptor.longLabel,
            valueLabel = signedTone(committed),
            value = committed.toFloat(),
            valueRange = descriptor.minimum..descriptor.maximum,
            steps = (((descriptor.maximum - descriptor.minimum) / descriptor.step).roundToInt() - 1).coerceAtLeast(0),
            modified = committed != defaultInt,
            tag = CaptureTestTags.tonemapParam(descriptor.jsonKey),
            onValueChange = { nextFloat ->
                val next = nextFloat.roundToInt()
                    .coerceIn(descriptor.minimum.roundToInt(), descriptor.maximum.roundToInt())
                val delta = next - committed
                if (delta != 0) {
                    haptics.sliderTick()
                    dispatch(ScrubTone(parameter, delta))
                }
            },
            onReset = {
                if (committed != defaultInt) dispatch(ScrubTone(parameter, defaultInt - committed))
            }
        )
    }
}

@Composable
private fun AgxParamSliderRow(
    key: String,
    label: String,
    param: com.rawr.camera.model.FilmSimQuickParam,
    dispatch: CaptureDispatch
) {
    val haptics = LocalCaptureHaptics.current
    val step = param.step.takeIf { it > 0f } ?: .05f
    val intervals = ((param.maximum - param.minimum) / step).roundToInt()
    val steps = if (intervals in 2..120) intervals - 1 else 0
    LookSheetSliderRow(
        label = label,
        valueLabel = param.displayValue,
        value = param.value,
        valueRange = param.minimum..param.maximum,
        steps = steps,
        modified = !param.isDefault,
        tag = "capture_agx_param_$key",
        onValueChange = { raw ->
            val snapped = if (step > 0f) {
                (kotlin.math.round((raw - param.minimum) / step) * step + param.minimum)
                    .coerceIn(param.minimum, param.maximum)
            } else raw.coerceIn(param.minimum, param.maximum)
            if (kotlin.math.abs(snapped - param.value) > step * .25f) {
                haptics.sliderTick()
                dispatchAgx(dispatch, key, snapped)
            }
        },
        onReset = { dispatchAgx(dispatch, key, null) }
    )
}

private const val LOOK_SHEET_LOOKS = "LOOKS"
private const val LOOK_SHEET_ADV = "ADV"

/** The tone controls by stage, as the look sheet's PARAMS tabs (catalog order inside each). */
private val LookToneTabs: List<Pair<String, List<TonemapParam>>> = listOf(
    "TONE" to listOf(
        TonemapCatalog.renderExposure,
        TonemapCatalog.highlights,
        TonemapCatalog.shadows,
        TonemapCatalog.midtones,
        TonemapCatalog.contrast
    ),
    "COLOUR" to listOf(TonemapCatalog.saturation, TonemapCatalog.vibrance),
    "OUTPUT" to listOf(TonemapCatalog.whites, TonemapCatalog.blacks)
)

private fun lookCardKind(id: com.rawr.camera.model.RenderProfileSelection): String = when (id) {
    is com.rawr.camera.model.RenderProfileSelection.Imported -> "LUT"
    is com.rawr.camera.model.RenderProfileSelection.Agx, is com.rawr.camera.model.RenderProfileSelection.SavedAgx -> "AGX"
    // Rawr 17U fork: the HLG and PQ profiles are HDR pictures, not log curves (they only share the LOG key).
    is com.rawr.camera.model.RenderProfileSelection.Log -> if (id.profile.isHdr) "HDR" else "LOG"
    is com.rawr.camera.model.RenderProfileSelection.BuiltIn -> "RAWR"
    // Rawr 17U fork: the look-engine selections (#230) have their own strip; here they fall back to the base card.
    else -> "RAWR"
}

/** The values RESET replaced: tone controls, render exposure and (AgX look) the AgX controls by strip key. */
private class LookSnapshot(
    val tone: Map<com.rawr.camera.model.ToneParameter, Int>,
    val renderExposureTenths: Int,
    val agx: Map<String, Float>
) {
    fun restore(dispatch: CaptureDispatch) {
        // RESET left every tone control at its default, so the way back is the saved value minus the default.
        tone.forEach { (parameter, value) ->
            val neutral = TonemapCatalog.forParameter(parameter).defaultValue.roundToInt()
            if (value != neutral) dispatch(ScrubTone(parameter, value - neutral))
        }
        agx.forEach { (key, value) -> if (key != AGX_STRIP_EXPOSURE_KEY) dispatchAgx(dispatch, key, value) }
        dispatch(SetRenderExposureTenths(renderExposureTenths))
    }

    companion object {
        fun of(state: CaptureUiState, agxQuick: com.rawr.camera.model.FilmSimQuickState?) = LookSnapshot(
            tone = TonemapCatalog.tone.associate { requireNotNull(it.param) to TonemapCatalog.valueOf(state, requireNotNull(it.param)) },
            renderExposureTenths = state.renderExposureTenths,
            agx = agxQuick?.params?.mapValues { it.value.value }.orEmpty()
        )
    }
}

private fun resetLook(state: CaptureUiState, agxQuick: com.rawr.camera.model.FilmSimQuickState?, dispatch: CaptureDispatch) {
    TonemapCatalog.tone.forEach { descriptor ->
        val parameter = requireNotNull(descriptor.param)
        val current = TonemapCatalog.valueOf(state, parameter)
        val neutral = descriptor.defaultValue.roundToInt()
        if (current != neutral) dispatch(ScrubTone(parameter, neutral - current))
    }
    agxQuick?.params?.keys?.forEach { key -> if (key != AGX_STRIP_EXPOSURE_KEY) dispatchAgx(dispatch, key, null) }
    dispatch(SetRenderExposureTenths(0))
}

@Composable
private fun LookCard(
    top: String,
    name: String,
    selected: Boolean,
    enabled: Boolean,
    tag: String,
    dim: Boolean = false,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onTap: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .testTag(tag)
            .alpha(if (dim && !selected) .42f else 1f)
            .clip(shape)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        enabled = enabled,
                        role = Role.RadioButton,
                        onLongClickLabel = onLongClickLabel?.let(::tr),
                        onLongClick = onLongClick,
                        onClick = onTap
                    )
                } else {
                    Modifier.clickable(enabled = enabled, role = Role.RadioButton, onClick = onTap)
                }
            )
            .semantics {
                contentDescription = tr("Render profile") + " " + name
                this.selected = selected
            }
    ) {
        LookPanelChoiceLabel(name, top, selected)
    }
}
