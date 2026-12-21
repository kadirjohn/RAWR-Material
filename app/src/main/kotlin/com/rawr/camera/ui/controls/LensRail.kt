package com.rawr.camera.ui.controls

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rawr.camera.architecture.*
import com.rawr.camera.model.*
import com.rawr.camera.ui.CaptureButton
import com.rawr.camera.ui.CaptureTestTags
import com.rawr.camera.ui.CaptureText
import com.rawr.camera.ui.captureColorSpec
import com.rawr.camera.ui.expressiveFastSpring
import com.rawr.camera.ui.mutedLabelColor
import kotlinx.coroutines.flow.first

private val TrailingNormal = Regex("""^(\d+(?:\.\d+)?[x×])\s+Normal$""", RegexOption.IGNORE_CASE)

private val MagnificationX = Regex("""(?<=\d)x(?=\s|$)""", RegexOption.IGNORE_CASE)

private fun lensRailLabels(lenses: List<LensCapability>): Map<String, String> {
    val labels = lenses.associate { lens ->
        val compact = TrailingNormal.matchEntire(lens.displayName)?.groupValues?.get(1) ?: lens.displayName
        lens.id to compact.replace(MagnificationX, "×")
    }
    val duplicateLabels = labels.values.groupingBy(String::uppercase).eachCount()
    return lenses.associate { lens ->
        val label = labels.getValue(lens.id)
        lens.id to if (duplicateLabels[label.uppercase()] == 1) label else lens.displayName
    }
}

private val LensPillShape = RoundedCornerShape(16.dp)

@Composable
internal fun LensRail(
    state: CaptureUiState,
    groups: List<PhysicalLensGroup>,
    preferredVariants: Map<String, String>,
    enabled: Boolean,
    overPreview: Boolean,
    pickerOpen: Boolean,
    onOpenPicker: () -> Unit,
    onClosePicker: () -> Unit,
    onPickVariant: (String) -> Unit,
    onSelectLens: (String) -> Unit,
    onOpenLensSettings: (String) -> Unit,
    modifier: Modifier
) {
    val profileId = state.capabilities.cameraProfileId
    val lenses = remember(groups, state.selectedLensId, profileId, preferredVariants) {
        groups.map { group -> group.representative(state.selectedLensId, profileId, preferredVariants) }
    }
    val labels = remember(lenses) { lensRailLabels(lenses) }
    val position = lenses.indexOfFirst { it.id == state.selectedLensId }.coerceAtLeast(0)
    val rail = rememberLazyListState(initialFirstVisibleItemIndex = position)
    val openGroup = if (pickerOpen) groups.firstOrNull { group -> group.lenses.any { it.id == state.selectedLensId } } else null
    if (openGroup != null) {
        LensVariantRow(
            group = openGroup,
            selectedLensId = state.selectedLensId,
            orientation = Orientation.Portrait,
            overPreview = overPreview,
            onPick = onPickVariant,
            onClose = onClosePicker,
            modifier = modifier
        )
        return
    }
    LaunchedEffect(rail, lenses, position) {
        if (rail.layoutInfo.visibleItemsInfo.none { it.index == position }) rail.scrollToItem(position)
        val item = snapshotFlow { rail.layoutInfo.visibleItemsInfo.firstOrNull { it.index == position } }
            .first { it != null } ?: return@LaunchedEffect
        val viewport = rail.layoutInfo
        val center = (viewport.viewportStartOffset + viewport.viewportEndOffset) / 2f
        rail.animateScrollBy(item.offset + item.size / 2f - center)
    }
    val scheme = MaterialTheme.colorScheme
    val edgeColor = scheme.background
    // Lightweight gradient edge scrims instead of CompositingStrategy.Offscreen + BlendMode.DstIn.
    val edgeFadeModifier = if (overPreview) Modifier else Modifier.drawWithCache {
        val fadeWidth = minOf(18.dp.toPx(), size.width / 2f)
        val right = size.width - fadeWidth
        val leftScrim = Brush.horizontalGradient(listOf(edgeColor, Color.Transparent), endX = fadeWidth)
        val rightScrim = Brush.horizontalGradient(listOf(Color.Transparent, edgeColor), startX = right, endX = size.width)
        val area = Size(fadeWidth, size.height)
        onDrawWithContent {
            drawContent()
            if (rail.canScrollBackward) drawRect(leftScrim, size = area)
            if (rail.canScrollForward) drawRect(rightScrim, topLeft = Offset(right, 0f), size = area)
        }
    }
    LazyRow(
        state = rail,
        modifier = modifier.height(CameraRowHeight).testTag(CaptureTestTags.LENS_RAIL).then(edgeFadeModifier),
        contentPadding = PaddingValues(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
    ) {
        itemsIndexed(lenses, key = { index, _ -> groups[index].id }) { index, lens ->
            val active = lens.id == state.selectedLensId
            val inactiveTint = if (overPreview) PreviewLabelMuted else mutedLabelColor()
            val pillFill by animateColorAsState(
                targetValue = when {
                    active && overPreview -> scheme.primaryContainer.copy(alpha = .78f)
                    active -> scheme.primaryContainer
                    else -> Color.Transparent
                },
                animationSpec = captureColorSpec(),
                label = "lensPillFill"
            )
            val pillBorder by animateColorAsState(
                targetValue = if (active) scheme.primary.copy(alpha = .45f) else Color.Transparent,
                animationSpec = captureColorSpec(),
                label = "lensPillBorder"
            )
            val textScale by animateFloatAsState(
                targetValue = if (active) 1.04f else 1f,
                animationSpec = expressiveFastSpring(),
                label = "lensScale"
            )
            val labelTint = if (active) scheme.onPrimaryContainer else inactiveTint
            CaptureButton(
                tag = CaptureTestTags.lens(lens.id),
                description = "Lens ${lens.displayName}",
                active = active,
                stateLabel = if (active && pickerOpen) "Picker open" else null,
                role = Role.RadioButton,
                enabled = enabled,
                modifier = Modifier.widthIn(min = 48.dp, max = 170.dp).height(CameraRowHeight),
                // Tapping the selected lens again opens its variants, when it has any.
                onClick = { if (!active) onSelectLens(lens.id) else if (groups[index].lenses.size > 1) onOpenPicker() },
                onHold = { onOpenLensSettings(lens.id) },
                holdLabel = "Lens settings"
            ) {
                Box(
                    Modifier
                        .height(30.dp)
                        .graphicsLayer { scaleX = textScale; scaleY = textScale }
                        .background(pillFill, LensPillShape)
                        .border(1.dp, pillBorder, LensPillShape)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CaptureText(
                        labels.getValue(lens.id),
                        labelTint,
                        Orientation.Portrait,
                        size = 14,
                        overPreview = overPreview && !active,
                        emphasized = active
                    )
                }
            }
        }
    }
}

/** Replaces the lens rail while open: the group label (tap to go back) and that group's variants. */
@Composable
private fun LensVariantRow(
    group: PhysicalLensGroup,
    selectedLensId: String,
    orientation: Orientation,
    overPreview: Boolean,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val muted = if (overPreview) PreviewLabelMuted else mutedLabelColor()
    Row(
        modifier.height(CameraRowHeight).testTag(CaptureTestTags.LENS_VARIANTS),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        CaptureButton(
            tag = CaptureTestTags.panelItem("lens_group_close"),
            description = "Close ${group.label} lens variants",
            modifier = Modifier.height(CameraRowHeight).widthIn(min = 48.dp),
            onClick = onClose
        ) {
            CaptureText(
                "‹ ${group.label}",
                muted,
                orientation, Modifier.padding(horizontal = 6.dp), size = 12, overPreview = overPreview
            )
        }
        Box(
            Modifier.size(width = 1.dp, height = 18.dp)
                .background(if (overPreview) PreviewLabelMuted.copy(alpha = .5f) else scheme.outlineVariant)
        )
        val variants = rememberLazyListState()
        // Only scroll when the variants overflow; short groups stay centred and fully visible.
        LaunchedEffect(variants, group) {
            snapshotFlow { variants.canScrollForward || variants.canScrollBackward }.first { it }
            variants.scrollToItem(group.lenses.indexOfFirst { it.id == selectedLensId }.coerceAtLeast(0))
        }
        LazyRow(
            Modifier.weight(1f).height(CameraRowHeight),
            state = variants,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        ) {
            items(group.lenses, key = { it.id }) { lens ->
                val active = lens.id == selectedLensId
                val pillFill by animateColorAsState(
                    targetValue = when {
                        active && overPreview -> scheme.primaryContainer.copy(alpha = .78f)
                        active -> scheme.primaryContainer
                        else -> Color.Transparent
                    },
                    animationSpec = captureColorSpec(),
                    label = "variantPillFill"
                )
                val pillBorder by animateColorAsState(
                    targetValue = if (active) scheme.primary.copy(alpha = .45f) else Color.Transparent,
                    animationSpec = captureColorSpec(),
                    label = "variantPillBorder"
                )
                CaptureButton(
                    tag = CaptureTestTags.panelItem("lens_option_${lens.id}"),
                    description = "Lens ${lens.displayName}",
                    active = active,
                    role = Role.RadioButton,
                    modifier = Modifier.widthIn(min = 48.dp).height(CameraRowHeight),
                    onClick = { onPick(lens.id) }
                ) {
                    Box(
                        Modifier
                            .height(30.dp)
                            .background(pillFill, LensPillShape)
                            .border(1.dp, pillBorder, LensPillShape)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CaptureText(
                            lens.displayName,
                            if (active) scheme.onPrimaryContainer else muted,
                            orientation, size = 14,
                            overPreview = overPreview && !active, emphasized = active
                        )
                    }
                }
            }
        }
    }
}
