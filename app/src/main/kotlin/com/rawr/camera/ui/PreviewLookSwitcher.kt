package com.rawr.camera.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.model.Orientation
import com.rawr.camera.settings.SettingsActivity
import com.rawr.camera.settings.model.RedesignControlSettings
import com.rawr.camera.settings.model.SettingsSection
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.rounded.ChevronRight

private const val LAYOUT_COUNT = 4

internal fun abbreviateLayoutName(style: Int): String = when (style) {
    0 -> "STD"
    1 -> "MIN"
    2 -> "CLSC"
    else -> "ORIG"
}

/**
 * Compact `< Layout >` quick-switcher pill anchored at the top-left corner of the actual
 * preview footage (`Studio` / `Minimal` / `Classic` / `Original`).
 * - Tap `<` or `>` to cycle capture screen layouts.
 * - Long-press anywhere on the pill to open Settings > Layout.
 * - Controlled by Settings > RAWR Material toggles > Preview layout switcher.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PreviewLookSwitcher(
    orientation: Orientation,
    modifier: Modifier = Modifier
) {
    if (!RedesignControlSettings.previewLookSwitcher) return
    val context = LocalContext.current
    val haptics = LocalCaptureHaptics.current
    val colorScheme = MaterialTheme.colorScheme
    val style = DockLayout.style.coerceIn(0, LAYOUT_COUNT - 1)
    val shortLabel = abbreviateLayoutName(style)
    val fullLabel = DockLayout.styleName

    val prevInteraction = remember { MutableInteractionSource() }
    val centerInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }

    val cycle: (Int) -> Unit = { delta ->
        haptics.selection()
        val next = (style + delta + LAYOUT_COUNT) % LAYOUT_COUNT
        DockLayout.setStyle(context, next)
    }

    val openLayoutSettings: () -> Unit = {
        haptics.longPress()
        context.startActivity(SettingsActivity.openIntent(context, SettingsSection.ControlStyle))
    }

    Row(
        modifier = modifier
            .testTag(CaptureTestTags.PREVIEW_LOOK_SWITCHER)
            .uprightInLandscape(orientation)
            .height(32.dp)
            .widthIn(min = 96.dp, max = 132.dp)
            .clip(CircleShape)
            .background(colorScheme.surfaceContainerHigh.copy(alpha = 0.78f), CircleShape)
            .border(0.75.dp, colorScheme.outlineVariant.copy(alpha = 0.44f), CircleShape)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 28.dp, height = 30.dp)
                .clip(CircleShape)
                .testTag(CaptureTestTags.PREVIEW_LOOK_PREV)
                .semantics { contentDescription = "Previous layout" }
                .combinedClickable(
                    role = Role.Button,
                    interactionSource = prevInteraction,
                    indication = ripple(bounded = true, radius = 14.dp),
                    onClick = { cycle(-1) },
                    onLongClickLabel = "Open Layout settings",
                    onLongClick = openLayoutSettings
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colorScheme.onSurface.copy(alpha = 0.90f),
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer { scaleX = -1f }
            )
        }

        Box(
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(min = 38.dp, max = 72.dp)
                .fillMaxHeight()
                .clip(CircleShape)
                .combinedClickable(
                    interactionSource = centerInteraction,
                    indication = ripple(bounded = true),
                    onClick = {},
                    onLongClickLabel = "Open Layout settings",
                    onLongClick = openLayoutSettings
                )
                .padding(horizontal = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = style to shortLabel,
                transitionSpec = {
                    val forward = (targetState.first - initialState.first + LAYOUT_COUNT) % LAYOUT_COUNT <= LAYOUT_COUNT / 2
                    val sign = if (forward) 1 else -1
                    (slideInHorizontally(expressiveFastSpring()) { sign * (it / 2) } + fadeIn(tween(110))) togetherWith
                        (slideOutHorizontally(tween(80)) { -sign * (it / 2) } + fadeOut(tween(70)))
                },
                contentAlignment = Alignment.Center,
                label = "previewLayoutLabel"
            ) { (_, shown) ->
                Text(
                    text = shown,
                    modifier = Modifier
                        .testTag(CaptureTestTags.PREVIEW_LOOK_LABEL)
                        .semantics { contentDescription = "Current layout: $fullLabel. Hold for Layout settings." },
                    color = colorScheme.onSurface,
                    fontFamily = CaptureMono,
                    style = TextStyle(
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        letterSpacing = 0.4.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        fontFeatureSettings = "tnum",
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
            }
        }

        Box(
            modifier = Modifier
                .size(width = 28.dp, height = 30.dp)
                .clip(CircleShape)
                .testTag(CaptureTestTags.PREVIEW_LOOK_NEXT)
                .semantics { contentDescription = "Next layout" }
                .combinedClickable(
                    role = Role.Button,
                    interactionSource = nextInteraction,
                    indication = ripple(bounded = true, radius = 14.dp),
                    onClick = { cycle(+1) },
                    onLongClickLabel = "Open Layout settings",
                    onLongClick = openLayoutSettings
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colorScheme.onSurface.copy(alpha = 0.90f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
