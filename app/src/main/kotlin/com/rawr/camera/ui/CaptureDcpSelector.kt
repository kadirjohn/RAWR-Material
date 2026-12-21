package com.rawr.camera.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.architecture.CaptureDispatch
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.DcpQuickState

/** A constant row height keeps the shutter steady when the optional DCP shortcut appears. */
@Composable
internal fun LensAndDcpSelector(
    state: CaptureUiState,
    dispatch: CaptureDispatch,
    modifier: Modifier,
    dcp: DcpQuickState?,
    onSelectDcp: (String?) -> Unit,
    enabled: Boolean = true,
    onOpenLensSettings: (String) -> Unit = {},
    /** Tele-Zoom-style lens buttons grouped by physical lens (compact layout); taller than 32 dp. */
    grouped: Boolean = false
) {
    Row(
        if (grouped) modifier.heightIn(min = 32.dp) else modifier.height(32.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f, fill = false)) {
            if (grouped) LensGroupSelector(state, dispatch, Modifier, enabled, onOpenLensSettings)
            else LensSelector(state, dispatch, Modifier, enabled, onOpenLensSettings)
        }
        // Rawr 17U fork, U6: held sideways, the camera switch ends the row (the row shows one side's lenses).
        if (grouped && lensSideSplit(state)) {
            Spacer(Modifier.width(6.dp))
            CameraSideSwitch(state, dispatch, enabled)
        }
        if (dcp != null && dcp.profiles.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            Box(Modifier.widthIn(max = 136.dp)) {
                var expanded by remember(dcp.lensId, enabled) { mutableStateOf(false) }
                val haptics = LocalCaptureHaptics.current
                val colorScheme = MaterialTheme.colorScheme
                val label = dcp.profiles.firstOrNull { it.file == dcp.selectedFile }?.name ?: "Default"
                val hasCustom = dcp.selectedFile != null
                val pillBg by animateColorAsState(
                    targetValue = when {
                        !enabled -> colorScheme.surfaceContainer.copy(alpha = 0.55f)
                        hasCustom -> colorScheme.secondaryContainer
                        else -> colorScheme.surfaceContainer
                    },
                    animationSpec = captureColorSpec(),
                    label = "dcpPillBg"
                )
                val pillFg by animateColorAsState(
                    targetValue = when {
                        !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        hasCustom -> colorScheme.onSecondaryContainer
                        else -> colorScheme.primary
                    },
                    animationSpec = captureColorSpec(),
                    label = "dcpPillFg"
                )
                Box {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                            .background(pillBg, CircleShape)
                            .captureClickable(
                                shape = CircleShape,
                                enabled = enabled,
                                role = Role.Button,
                                pressedScale = 0.94f
                            ) {
                                haptics.selection()
                                expanded = true
                            }
                            .testTag(CaptureTestTags.DCP_PROFILE)
                            .semantics { contentDescription = "DCP profile: $label. Tap to choose." }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "DCP · $label",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.marqueeIfLong(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = pillFg
                        )
                    }
                    DropdownMenu(
                        expanded = expanded && enabled,
                        onDismissRequest = { expanded = false },
                        containerColor = colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        val options = listOf(null to "Camera default") + dcp.profiles.map { it.file to it.name }
                        options.forEach { (file, name) ->
                            val isSelected = file == dcp.selectedFile
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        name,
                                        color = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 12.sp
                                    )
                                },
                                modifier = Modifier
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) colorScheme.primaryContainer else Color.Transparent)
                                    .testTag(CaptureTestTags.dcpOption(file))
                                    .semantics { selected = isSelected },
                                onClick = { expanded = false; haptics.selection(); onSelectDcp(file) }
                            )
                        }
                    }
                }
            }
        }
    }
}
