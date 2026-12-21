package com.rawr.camera.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.rawr.camera.architecture.CaptureAction
import com.rawr.camera.architecture.CloseFocusSelector
import com.rawr.camera.architecture.SetCaptureMode
import com.rawr.camera.architecture.SetTeleZoomMm
import com.rawr.camera.architecture.ToggleMonitorPanel
import com.rawr.camera.architecture.ToggleOverlayArmed
import com.rawr.camera.fixtures.CaptureFixtures
import com.rawr.camera.model.CaptureControlLayout
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.Orientation
import com.rawr.camera.model.OverlayMode
import com.rawr.camera.model.RenderProfileQuickState
import com.rawr.camera.model.TeleZoomStyle
import com.rawr.camera.model.ViewfinderQuickState
import com.rawr.camera.registerComposeTestActivity
import com.rawr.camera.settings.model.LandscapeLayoutSettings
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp")
class CaptureSheetAndGesturesTest {
    init { registerComposeTestActivity() }

    @get:Rule val compose = createComposeRule()

    @After
    fun cleanUpSharedState() {
        SliderBar.close()
        TeleZoomSheetState.open = false
        TeleZoomSheetState.alwaysOn = false
    }

    @Test
    fun sliderBarDismissesOnSwipeDown() {
        SliderBar.toggle(
            SliderBarSpec(
                tag = CaptureTestTags.COMPACT_SS,
                title = "SS",
                labels = listOf("1/1000", "1/500", "1/250", "1/125"),
                autoLabel = "AUTO",
                onAuto = {},
                onSelect = {}
            ),
            currentIndex = 1
        )
        compose.setContent {
            CaptureTheme {
                Box(Modifier.fillMaxWidth()) {
                    SliderBarView(visible = true)
                }
            }
        }
        compose.onNodeWithTag("slider_bar_${CaptureTestTags.COMPACT_SS}")
            .assertIsDisplayed()
            .performTouchInput { swipeDown() }
        compose.waitForIdle()
        assertNull(SliderBar.spec)
    }

    @Test
    fun viewfinderQuickSheetSwitchesMaterialTabsAndDismissesOnSwipeDown() {
        var open by mutableStateOf(true)
        var tab by mutableStateOf(QuickSheetTab.Exposure)
        compose.setContent {
            CaptureTheme {
                if (open) {
                    ViewfinderQuickPanel(
                        quick = ViewfinderQuickState(eyeControls = true),
                        spotActive = false,
                        onEvent = {},
                        state = CaptureUiState(capabilities = CaptureFixtures.baseline()),
                        dispatch = {},
                        tab = tab,
                        onTab = { tab = it },
                        onClose = { open = false },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        compose.onNodeWithTag("quick_sheet").assertIsDisplayed()
        compose.onNodeWithTag("quick_sheet_tab_monitor").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(QuickSheetTab.Monitor, tab) }
        compose.onNodeWithTag("quick_sheet").performTouchInput { swipeDown() }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertFalse(open)
    }

    @Test
    fun teleZoomSheetSelectsPresetAndDismissesOnSwipeDown() {
        TeleZoomSheetState.open = true
        TeleZoomSheetState.alwaysOn = false
        TeleZoomSheetState.style = TeleZoomStyle.BAR
        val actions = mutableListOf<CaptureAction>()
        compose.setContent {
            CaptureTheme {
                if (TeleZoomSheetState.open) {
                    TeleZoomSheet(
                        state = CaptureUiState(capabilities = CaptureFixtures.baseline(), teleZoomMm = 75),
                        dispatch = { actions += it },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        compose.onNodeWithTag("tele_sheet_85").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(actions.any { it is SetTeleZoomMm && it.mm == 85 }, "Expected SetTeleZoomMm(85) in $actions")
        compose.onNodeWithTag("tele_zoom_sheet").performTouchInput { swipeDown() }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertFalse(TeleZoomSheetState.open)
    }

    @Test
    fun whiteBalanceSheetRendersMaterialControlsAndCloses() {
        val actions = mutableListOf<CaptureAction>()
        compose.setContent {
            CaptureTheme {
                WhiteBalanceSheet(
                    state = CaptureUiState(
                        capabilities = CaptureFixtures.baseline(),
                        whiteBalancePanelOpen = true
                    ),
                    dispatch = { actions += it }
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.WB_PANEL).assertIsDisplayed()
        compose.onNodeWithTag("wb_temp_slider").assertIsDisplayed()
        compose.onNodeWithTag("wb_tint_slider").assertIsDisplayed()
        compose.onNodeWithTag(CaptureTestTags.whiteBalance(com.rawr.camera.model.WhiteBalanceMode.ManualTempTint.name))
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag(CaptureTestTags.whiteBalance("Pick"))
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(actions.contains(com.rawr.camera.architecture.ToggleWhiteBalancePick))
        assertTrue(actions.any { it is com.rawr.camera.architecture.SetWhiteBalanceTempTint })
    }

    @Test
    fun modeSelectorStripSwitchesPhotoAndVideo() {
        val actions = mutableListOf<CaptureAction>()
        compose.setContent {
            CaptureTheme {
                ModeSelectorStrip(
                    state = CaptureUiState(
                        capabilities = CaptureFixtures.baseline(),
                        captureMode = CaptureMode.Photo
                    ),
                    dispatch = { actions += it }
                )
            }
        }
        compose.onNodeWithText("Photo").assertIsDisplayed()
        compose.onNodeWithText("Video").assertIsDisplayed()
        compose.onNodeWithTag(CaptureTestTags.captureMode(CaptureMode.Video.name))
            .assertIsDisplayed()
            .performClick()
        assertEquals(listOf<CaptureAction>(SetCaptureMode(CaptureMode.Video)), actions)
    }

    @Test
    fun modeSelectorStripSwitchesOnHorizontalSwipe() {
        val actions = mutableListOf<CaptureAction>()
        compose.setContent {
            CaptureTheme {
                ModeSelectorStrip(
                    state = CaptureUiState(
                        capabilities = CaptureFixtures.baseline(),
                        captureMode = CaptureMode.Photo
                    ),
                    dispatch = { actions += it }
                )
            }
        }
        compose.onNodeWithTag(CaptureTestTags.MODE_SELECTOR)
            .assertIsDisplayed()
            .performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(listOf<CaptureAction>(SetCaptureMode(CaptureMode.Video)), actions)
    }

    @Test
    fun switchingVideoToPhotoWithFilmSimEnabledDoesNotAutoOpenFilmSheet() {
        LookSheetState.open = false
        var mode by mutableStateOf(CaptureMode.Video)
        compose.setContent {
            CaptureTheme {
                val isVideo = mode == CaptureMode.Video
                CompactViewfinderStrip(
                    state = CaptureUiState(
                        capabilities = CaptureFixtures.baseline(),
                        captureMode = mode,
                        filmSimEnabled = true
                    ),
                    dispatch = {},
                    modifier = Modifier.fillMaxWidth(),
                    forceTonemapStrip = isVideo,
                    filmQuick = com.rawr.camera.model.FilmSimQuickState(
                        activePresetName = "Portra 400",
                        selectedPresetId = "portra400",
                        modified = false
                    )
                )
            }
        }
        compose.waitForIdle()
        assertFalse(LookSheetState.open)
        mode = CaptureMode.Photo
        compose.waitForIdle()
        assertFalse(LookSheetState.open)
    }

    @Test
    fun lensGroupSelectorRapidOpenCloseDoesNotLeavePopupStuck() {
        val lens1 = com.rawr.camera.model.LensCapability(
            id = "tele_1",
            displayName = "95mm",
            group = "tele"
        )
        val lens2 = com.rawr.camera.model.LensCapability(
            id = "tele_2",
            displayName = "95mm 50MP",
            group = "tele"
        )
        val caps = CaptureFixtures.baseline().copy(lenses = listOf(lens1, lens2))
        val actions = mutableListOf<CaptureAction>()
        compose.setContent {
            CaptureTheme {
                LensGroupSelector(
                    state = CaptureUiState(
                        capabilities = caps,
                        selectedLensId = "tele_1",
                        lensBarGrouping = com.rawr.camera.settings.model.LensBarGrouping.Grouped
                    ),
                    dispatch = { actions += it },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        val anchor = compose.onNodeWithTag(CaptureTestTags.lens("tele_1"))
        anchor.assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(350)
        compose.waitForIdle()
        val firstVariant = compose.onNodeWithTag(CaptureTestTags.lens("tele_1") + "_variant")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val secondVariant = compose.onNodeWithTag(CaptureTestTags.lens("tele_2") + "_variant")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertEquals(firstVariant.top, secondVariant.top, 2f)
        assertTrue(secondVariant.left > firstVariant.left)
        anchor.performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.lens("tele_2") + "_variant").assertDoesNotExist()
        anchor.performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(350)
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.lens("tele_2") + "_variant").assertIsDisplayed()
    }

    @Test
    fun afTargetShowsExposureRailImmediatelyWhileSettling() {
        val caps = CaptureFixtures.baseline()
        compose.setContent {
            CaptureTheme {
                Box(Modifier.width(400.dp).height(600.dp)) {
                    AfTarget(
                        state = CaptureUiState(
                            capabilities = caps,
                            focus = com.rawr.camera.model.FocusUiState(
                                status = com.rawr.camera.model.TargetStatus.Settling
                            )
                        ),
                        dispatch = {}
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.AF_TARGET).assertIsDisplayed()
        compose.onNodeWithTag(CaptureTestTags.FOCUS_EV_RAIL).assertIsDisplayed()
    }

    @Test
    fun afTargetShowsExposureRailInLandscapeAndBackendSyncedLockLabels() {
        val caps = CaptureFixtures.baseline()
        var exposureMode by mutableStateOf(com.rawr.camera.model.ExposureMode.Auto)
        val previousTurn = DeviceLandscapeSide.rotationDegrees
        DeviceLandscapeSide.rotationDegrees = 90
        try {
            compose.setContent {
                CaptureTheme {
                    Box(Modifier.width(400.dp).height(600.dp)) {
                        AfTarget(
                            state = CaptureUiState(
                                capabilities = caps,
                                orientation = Orientation.Landscape,
                                exposureControl = com.rawr.camera.model.ExposureControlState.initial(caps).copy(
                                    mode = exposureMode
                                ),
                                focus = com.rawr.camera.model.FocusUiState(
                                    mode = com.rawr.camera.model.FocusMode.AfLock,
                                    status = com.rawr.camera.model.TargetStatus.Settled
                                )
                            ),
                            dispatch = {}
                        )
                    }
                }
            }
            compose.mainClock.advanceTimeBy(250)
            compose.waitForIdle()
            compose.onNodeWithTag(CaptureTestTags.FOCUS_EV_RAIL).assertIsDisplayed()
            compose.onNodeWithText("AF LOCK").assertIsDisplayed()

            exposureMode = com.rawr.camera.model.ExposureMode.Manual
            compose.waitForIdle()
            compose.onNodeWithText("AE/AF LOCK").assertIsDisplayed()
        } finally {
            DeviceLandscapeSide.rotationDegrees = previousTurn
        }
    }

    @Test
    fun keptLandscapeWbCellSplitsTempAndTintWithoutEllipsis() {
        val prevKept = PanelPlace.keptLandscape
        PanelPlace.keptLandscape = true
        try {
            val caps = CaptureFixtures.baseline()
            compose.setContent {
                CaptureTheme {
                    androidx.compose.runtime.CompositionLocalProvider(LocalCompactParamOneLine provides true) {
                        Box(Modifier.width(400.dp).height(CaptureDimens.KeptLandscapeExposureRowHeight)) {
                            CompactWbButton(
                                state = CaptureUiState(
                                    capabilities = caps,
                                    orientation = Orientation.Landscape,
                                    whiteBalanceMode = com.rawr.camera.model.WhiteBalanceMode.ManualTempTint,
                                    whiteBalanceTemperatureK = 4650,
                                    whiteBalanceTint = -12
                                ),
                                dispatch = {},
                                modifier = Modifier.width(80.dp).height(CaptureDimens.KeptLandscapeExposureRowHeight)
                            )
                        }
                    }
                }
            }
            compose.waitForIdle()
            if (ValuesBelowPicture.enabled) {
                compose.onNodeWithText("4650K").assertIsDisplayed()
                compose.onNodeWithText("-12").assertIsDisplayed()
            }
        } finally {
            PanelPlace.keptLandscape = prevKept
        }
    }

    @Test
    fun lensButtonCentersTextWithoutDropdownArrowAndStillOpensVariants() {
        val wide = com.rawr.camera.model.LensCapability(
            id = "tele_1",
            displayName = "69mm",
            group = "tele"
        )
        val tele50 = com.rawr.camera.model.LensCapability(
            id = "tele_2",
            displayName = "69mm 50MP",
            group = "tele"
        )
        val caps = CaptureFixtures.baseline().copy(lenses = listOf(wide, tele50))
        compose.setContent {
            CaptureTheme {
                LensGroupSelector(
                    state = CaptureUiState(
                        capabilities = caps,
                        selectedLensId = "tele_1",
                        lensBarGrouping = com.rawr.camera.settings.model.LensBarGrouping.Grouped
                    ),
                    dispatch = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        compose.waitForIdle()
        val buttonBounds = compose.onNodeWithTag(CaptureTestTags.lens("tele_1"))
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val textBounds = compose.onNodeWithText("69mm")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val buttonCenterX = (buttonBounds.left + buttonBounds.right) / 2f
        val textCenterX = (textBounds.left + textBounds.right) / 2f
        assertEquals(buttonCenterX, textCenterX, 2f)

        compose.onNodeWithTag(CaptureTestTags.lens("tele_1")).performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(350)
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.lens("tele_2") + "_variant").assertIsDisplayed()
    }

    @Test
    fun monetPresetAndFollowSystemToggleActivateDynamicAppTheme() {
        val previousPreset = CapturePalette.preset
        val previousDynamic = CapturePalette.dynamicColors
        try {
            CapturePalette.selectPreset(ThemePreset.Monet)
            assertTrue(CapturePalette.isMonetActive)
            CapturePalette.selectPreset(ThemePreset.Leica)
            CapturePalette.updateDynamicColors(true)
            assertTrue(CapturePalette.isMonetActive)
            CapturePalette.updateDynamicColors(false)
            assertFalse(CapturePalette.isMonetActive)
        } finally {
            CapturePalette.selectPreset(previousPreset)
            CapturePalette.updateDynamicColors(previousDynamic)
        }
    }

    @Test
    fun monitorPanelAndFocusControlsDismissOnSwipeDown() {
        val actions = mutableListOf<CaptureAction>()
        compose.setContent {
            CaptureTheme {
                Box(Modifier.fillMaxWidth()) {
                    MonitorPanel(
                        state = CaptureUiState(capabilities = CaptureFixtures.baseline()),
                        dispatch = {},
                        modifier = Modifier,
                        onClose = { actions += ToggleMonitorPanel }
                    )
                }
            }
        }
        compose.onNodeWithTag(CaptureTestTags.MONITOR_PANEL)
            .assertIsDisplayed()
            .performTouchInput { swipeDown(startY = top + 20f, endY = bottom - 20f) }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertTrue(actions.contains(ToggleMonitorPanel))
    }

    @Test
    fun focusBottomControlsDismissOnSwipeDown() {
        val actions = mutableListOf<CaptureAction>()
        compose.setContent {
            CaptureTheme {
                Box(Modifier.fillMaxWidth()) {
                    FocusBottomControls(
                        state = CaptureUiState(capabilities = CaptureFixtures.baseline()),
                        dispatch = { actions += it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("focus_bottom_panel")
                            .swipeDownToDismiss { actions += CloseFocusSelector }
                    )
                }
            }
        }
        compose.onNodeWithTag("focus_bottom_panel")
            .assertIsDisplayed()
            .performTouchInput { swipeDown() }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertTrue(actions.contains(CloseFocusSelector))
    }

    @Test
    fun physicalCaptureLayoutRendersClassicCompactSidewaysAndKeptLandscape() {
        var layoutMode by mutableStateOf(CaptureControlLayout.Classic)
        var orientation by mutableStateOf(Orientation.Portrait)
        var keepBottom by mutableStateOf(false)
        val caps = CaptureFixtures.baseline()
        compose.setContent {
            val ctx = LocalContext.current
            DockLayout.useForTests(2)
            LandscapeLayoutSettings.load(ctx)
            LandscapeLayoutSettings.update(keepBottom)
            CaptureTheme {
                Box(Modifier.width(400.dp).height(800.dp)) {
                    ClassicCaptureLayout(
                        state = CaptureUiState(
                            capabilities = caps,
                            captureLayout = layoutMode,
                            orientation = orientation
                        ),
                        dispatch = {},
                        renderProfiles = RenderProfileQuickState(),
                        onSelectRenderProfile = {},
                        onOpenSettings = {},
                        latestImageUri = null,
                        onOpenLatestImage = {},
                        onOpenRenderer = {},
                        onOpenFilmSimSettings = {},
                        modifier = Modifier.width(400.dp).height(800.dp)
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.SHUTTER).assertIsDisplayed()
        compose.onNodeWithTag(CaptureTestTags.MODE_SELECTOR).assertIsDisplayed()
        assertFalse(PanelPlace.below)

        layoutMode = CaptureControlLayout.Compact
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.SHUTTER).assertIsDisplayed()
        if (ValuesBelowPicture.enabled) {
            assertTrue(PanelPlace.below)
            assertFalse(PanelPlace.sideways)
        }

        orientation = Orientation.Landscape
        keepBottom = false
        compose.runOnIdle { LandscapeLayoutSettings.update(false) }
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.SHUTTER).assertIsDisplayed()
        if (ValuesBelowPicture.enabled) {
            assertTrue(PanelPlace.sideways)
            assertFalse(PanelPlace.keptLandscape)
        }

        keepBottom = true
        compose.runOnIdle { LandscapeLayoutSettings.update(true) }
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.SHUTTER).assertIsDisplayed()
        if (ValuesBelowPicture.enabled) {
            assertFalse(PanelPlace.sideways)
            assertTrue(PanelPlace.keptLandscape)
        }
    }

    @Test
    fun segmentedExposureAndFocusModeCapsulesDispatchActions() {
        val actions = mutableListOf<CaptureAction>()
        val caps = CaptureFixtures.baseline()
        compose.setContent {
            CaptureTheme {
                Box(Modifier.fillMaxWidth()) {
                    QuickControlsRow(
                        state = CaptureUiState(capabilities = caps),
                        dispatch = { actions += it }
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.EXPOSURE_MODE_BAR).assertIsDisplayed()
        compose.onNodeWithTag(CaptureTestTags.exposureMode("Manual")).performClick()
        compose.waitForIdle()
        assertTrue(actions.contains(com.rawr.camera.architecture.SetExposureMode(com.rawr.camera.model.ExposureMode.Manual)))
    }

    @Test
    fun leicaTonalThemeSetsDistinctPrimaryContainerAndWarmTintedSurfaces() {
        val previousPreset = CapturePalette.preset
        val previousDynamic = CapturePalette.dynamicColors
        var scheme: androidx.compose.material3.ColorScheme? = null
        try {
            CapturePalette.selectPreset(ThemePreset.Leica)
            CapturePalette.updateDynamicColors(false)
            compose.setContent {
                CaptureTheme {
                    scheme = androidx.compose.material3.MaterialTheme.colorScheme
                }
            }
            compose.waitForIdle()
            val resolved = requireNotNull(scheme)
            assertEquals(CaptureColors.ViewfinderGround, resolved.background)
            assertTrue(resolved.primaryContainer != resolved.primary)
            assertTrue(resolved.surfaceContainerLow.red > resolved.surfaceContainerLow.blue)
            assertTrue(resolved.surfaceContainerHigh != resolved.surfaceContainerLow)
        } finally {
            CapturePalette.selectPreset(previousPreset)
            CapturePalette.updateDynamicColors(previousDynamic)
        }
    }

    @Test
    fun dynamicUserConfiguredLensLabelsRenderCenteredInUnifiedCapsule() {
        val lenses = listOf(
            com.rawr.camera.model.LensCapability(id = "custom_28", displayName = "28mm", group = "g28"),
            com.rawr.camera.model.LensCapability(id = "custom_85", displayName = "85mm 50MP", group = "g85"),
            com.rawr.camera.model.LensCapability(id = "custom_macro", displayName = "Macro", group = "gmacro")
        )
        val caps = CaptureFixtures.baseline().copy(lenses = lenses)
        compose.setContent {
            CaptureTheme {
                LensGroupSelector(
                    state = CaptureUiState(
                        capabilities = caps,
                        selectedLensId = "custom_85",
                        lensBarGrouping = com.rawr.camera.settings.model.LensBarGrouping.Grouped
                    ),
                    dispatch = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        compose.waitForIdle()
        listOf("custom_28" to "28mm", "custom_85" to "85mm", "custom_macro" to "Macro").forEach { (id, text) ->
            val buttonBounds = compose.onNodeWithTag(CaptureTestTags.lens(id))
                .assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            val textBounds = compose.onNodeWithText(text)
                .assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            assertEquals(
                (buttonBounds.left + buttonBounds.right) / 2f,
                (textBounds.left + textBounds.right) / 2f,
                2.5f
            )
        }
        compose.onNodeWithText("50MP").assertIsDisplayed()
    }

    @Test
    fun topBarExposesAllPhotoAndVideoControlsAndDispatchesActions() {
        val actions = mutableListOf<CaptureAction>()
        var mode by mutableStateOf(CaptureMode.Photo)
        var settingsOpened = 0
        val caps = CaptureFixtures.baseline()
        compose.setContent {
            DockLayout.useForTests(2)
            CaptureTheme {
                CaptureTopBar(
                    state = CaptureUiState(capabilities = caps, captureMode = mode),
                    dispatch = { actions += it },
                    onOpenSettings = { settingsOpened++ }
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.TOPBAR_JPEG).assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("file_Dng").performClick()
        compose.onNodeWithTag("topbar_photo_aspect").assertIsDisplayed()
        compose.onNodeWithTag(CaptureTestTags.TOPBAR_SELF_TIMER).assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("topbar_timer_ThreeSeconds").performClick()
        compose.onNodeWithTag(CaptureTestTags.TOPBAR_WHITE_BALANCE).assertIsDisplayed().performClick()
        compose.onNodeWithTag(CaptureTestTags.TOPBAR_MONITOR).assertIsDisplayed().performClick()
        compose.onNodeWithTag(CaptureTestTags.TOPBAR_SETTINGS).assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(actions.contains(com.rawr.camera.architecture.SetOutputFormat(com.rawr.camera.model.CaptureOutputFormat.Dng)))
        assertTrue(actions.contains(com.rawr.camera.architecture.SetCaptureSelfTimer(com.rawr.camera.settings.model.SelfTimer.ThreeSeconds)))
        assertTrue(actions.contains(com.rawr.camera.architecture.ToggleWhiteBalancePanel))
        assertTrue(actions.contains(com.rawr.camera.architecture.ToggleMonitorPanel))
        assertEquals(1, settingsOpened)

        mode = CaptureMode.Video
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.TOPBAR_VIDEO_RESOLUTION).assertExists().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithTag("video_res_HD1080").performClick()
        compose.onNodeWithTag("topbar_video_aspect").assertExists()
        compose.onNodeWithTag(CaptureTestTags.TOPBAR_VIDEO_FPS).assertExists().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithTag("video_fps_60").performClick()
        compose.onNodeWithTag(CaptureTestTags.TOPBAR_VIDEO_LOG).assertExists().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("topbar_video_codec").assertExists()
        compose.onNodeWithTag(CaptureTestTags.TOPBAR_SELF_TIMER).assertExists()
        compose.onNodeWithTag(CaptureTestTags.TOPBAR_WHITE_BALANCE).assertIsDisplayed()
        compose.onNodeWithTag(CaptureTestTags.TOPBAR_MONITOR).assertIsDisplayed()
        compose.onNodeWithTag(CaptureTestTags.TOPBAR_SETTINGS).assertIsDisplayed()
        compose.waitForIdle()
        assertTrue(actions.contains(com.rawr.camera.architecture.SetVideoResolution(com.rawr.camera.video.VideoResolutionMode.HD1080)))
        assertTrue(actions.contains(com.rawr.camera.architecture.SetVideoFps(60)))
        assertTrue(actions.contains(com.rawr.camera.architecture.ToggleVideoLog))
    }

    @Test
    fun morphingShutterSideTogglesDispatchMultiframeFilmAndLookSheetState() {
        val actions = mutableListOf<CaptureAction>()
        val caps = CaptureFixtures.baseline()
        LookSheetState.open = false
        compose.setContent {
            CaptureTheme {
                CaptureControls(
                    state = CaptureUiState(
                        capabilities = caps,
                        captureLayout = com.rawr.camera.model.CaptureControlLayout.Compact
                    ),
                    dispatch = { actions += it },
                    latestImageUri = null,
                    onOpenLatestImage = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.COMPACT_MULTIFRAME).assertIsDisplayed().performClick()
        compose.onNodeWithTag(CaptureTestTags.COMPACT_FILMSIM).assertIsDisplayed().performClick()
        compose.onNodeWithTag("capture_look_sheet_button").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(actions.contains(com.rawr.camera.architecture.ToggleMultiframe))
        assertTrue(actions.contains(com.rawr.camera.architecture.ToggleFilmSim))
        assertTrue(LookSheetState.open)
    }

    @Test
    fun keptLandscapeShutterTogglesAndTopBarPillsDoNotOverlapOrClip() {
        val prevKept = PanelPlace.keptLandscape
        val prevRot = DeviceLandscapeSide.rotationDegrees
        PanelPlace.keptLandscape = true
        val caps = CaptureFixtures.baseline()
        try {
            DeviceLandscapeSide.rotationDegrees = 90
            compose.setContent {
                CaptureTheme {
                    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth()) {
                        CaptureTopBar(
                            state = CaptureUiState(
                                capabilities = caps,
                                orientation = Orientation.Landscape
                            ),
                            dispatch = {},
                            onOpenSettings = {}
                        )
                        CaptureControls(
                            state = CaptureUiState(
                                capabilities = caps,
                                orientation = Orientation.Landscape,
                                captureLayout = com.rawr.camera.model.CaptureControlLayout.Compact,
                                experimentalMultiframeEnabled = true,
                                filmSimEnabled = true
                            ),
                            dispatch = {},
                            latestImageUri = null,
                            onOpenLatestImage = {},
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            listOf(90, 270).forEach { rot ->
                compose.runOnIdle { DeviceLandscapeSide.rotationDegrees = rot }
                compose.mainClock.advanceTimeBy(600)
                compose.waitForIdle()
                val hdrBox = compose.onNodeWithTag(CaptureTestTags.COMPACT_MULTIFRAME).fetchSemanticsNode().boundsInRoot
                val filmBox = compose.onNodeWithTag(CaptureTestTags.COMPACT_FILMSIM).fetchSemanticsNode().boundsInRoot
                val filmCaption = compose.onNodeWithText("Film").fetchSemanticsNode().boundsInRoot
                val shutter = compose.onNodeWithTag(CaptureTestTags.SHUTTER).fetchSemanticsNode().boundsInRoot
                assertTrue(hdrBox.right <= filmBox.left + 1f, "HDR+ box overlapped Film box at rot=$rot: shutter=$shutter hdr=$hdrBox film=$filmBox")
                assertTrue(
                    filmCaption.right <= hdrBox.left + 1f || filmCaption.left >= hdrBox.right - 1f,
                    "Film caption overlapped HDR+ icon at rot=$rot: shutter=$shutter hdr=$hdrBox film=$filmBox caption=$filmCaption"
                )
                val dngPill = compose.onNodeWithTag(CaptureTestTags.TOPBAR_JPEG).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                val dngText = compose.onNodeWithText("RAW\nJPG").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                assertTrue(dngText.top >= dngPill.top - 1f && dngText.bottom <= dngPill.bottom + 1f)
            }
        } finally {
            PanelPlace.keptLandscape = prevKept
            DeviceLandscapeSide.rotationDegrees = prevRot
        }
    }

    @Test
    fun monitorMetricReserveKeepsWordValuesTheSameWidth() {
        var value by mutableStateOf("GYRO")
        compose.setContent {
            CaptureTheme {
                MonitorMetric("STAB", value, reserve = "GYRO", modifier = Modifier.testTag("stab_metric"))
            }
        }
        val gyroWidth = compose.onNodeWithTag("stab_metric").fetchSemanticsNode().boundsInRoot.width
        compose.runOnIdle { value = "OIS" }
        val oisWidth = compose.onNodeWithTag("stab_metric").fetchSemanticsNode().boundsInRoot.width
        compose.runOnIdle { value = "OFF" }
        val offWidth = compose.onNodeWithTag("stab_metric").fetchSemanticsNode().boundsInRoot.width
        assertEquals(gyroWidth, oisWidth, "STAB shifted the line going GYRO -> OIS")
        assertEquals(gyroWidth, offWidth, "STAB shifted the line going GYRO -> OFF")
        // The reserved width is invisible and silent: only the shown value is in the semantics tree.
        compose.onNodeWithText(" OFF").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText(" GYRO").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun shutterFiresTouchHapticOnDownAndCapturesOnlyOnReleaseInside() {
        val actions = mutableListOf<CaptureAction>()
        var touchTicks = 0
        var captureClicks = 0
        val fakeHaptics = object : CaptureHaptics {
            override fun detent() = Unit
            override fun selection() = Unit
            override fun longPress() = Unit
            override fun shutterTouch() { touchTicks++ }
            override fun capture() { captureClicks++ }
            override fun success() = Unit
            override fun failure() = Unit
        }
        val caps = CaptureFixtures.baseline()
        compose.setContent {
            CaptureTheme {
                androidx.compose.runtime.CompositionLocalProvider(LocalCaptureHaptics provides fakeHaptics) {
                    CaptureControls(
                        state = CaptureUiState(
                            capabilities = caps,
                            captureLayout = CaptureControlLayout.Compact
                        ),
                        dispatch = { actions += it },
                        latestImageUri = null,
                        onOpenLatestImage = {},
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        compose.waitForIdle()

        val shutter = compose.onNodeWithTag(CaptureTestTags.SHUTTER).assertIsDisplayed()
        shutter.performTouchInput { down(center) }
        compose.waitForIdle()
        assertEquals(1, touchTicks)
        assertEquals(0, captureClicks)
        assertTrue(actions.isEmpty())

        shutter.performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(1, touchTicks)
        assertEquals(1, captureClicks)
        assertEquals(listOf<CaptureAction>(com.rawr.camera.architecture.TriggerCapture), actions)

        // Pressing down and dragging off cancels capture cleanly without firing the release click.
        shutter.performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(500f, 0f))
            up()
        }
        compose.waitForIdle()
        assertEquals(2, touchTicks)
        assertEquals(1, captureClicks)
        assertEquals(1, actions.size)
    }

    @Test
    fun compactControlVerticalSwipeOpensWheelAndHorizontalSwipeOpensTemporarySliderUntilRelease() {
        val prevVert = com.rawr.camera.settings.model.RedesignControlSettings.verticalSwipeQuickScrub
        val prevHoriz = com.rawr.camera.settings.model.RedesignControlSettings.horizontalSwipeQuickSlider
        com.rawr.camera.settings.model.RedesignControlSettings.updateVerticalSwipeQuickScrub(true)
        com.rawr.camera.settings.model.RedesignControlSettings.updateHorizontalSwipeQuickSlider(true)
        val actions = mutableListOf<CaptureAction>()
        val caps = CaptureFixtures.baseline()
        try {
            compose.setContent {
                CaptureTheme {
                    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth()) {
                        ScrubReadoutOverlay()
                        SliderBarView(visible = true)
                        CompactExposureButton(
                            parameter = com.rawr.camera.model.ExposureParameter.Ev,
                            state = CaptureUiState(capabilities = caps),
                            dispatch = { actions += it },
                            modifier = Modifier.width(84.dp).height(48.dp)
                        )
                    }
                }
            }
            compose.waitForIdle()
            val ev = compose.onNodeWithTag(CaptureTestTags.COMPACT_EV).assertIsDisplayed()

            // 1. Vertical swipe opens the floating slot wheel (ScrubReadout), NOT SliderBar.
            ev.performTouchInput {
                down(center)
                moveBy(androidx.compose.ui.geometry.Offset(0f, -140f))
            }
            compose.waitForIdle()
            assertEquals(CaptureTestTags.COMPACT_EV, ScrubReadout.activeTag)
            assertNull(SliderBar.spec)
            assertTrue(actions.isNotEmpty(), "Vertical swipe should scrub EV")
            ev.performTouchInput { up() }
            compose.waitForIdle()
            assertNull(ScrubReadout.activeTag)

            // 2. Horizontal swipe opens SliderBar temporarily (NOT ScrubReadout) and closes it on release.
            actions.clear()
            ev.performTouchInput {
                down(center)
                moveBy(androidx.compose.ui.geometry.Offset(140f, 0f))
            }
            compose.waitForIdle()
            assertEquals(CaptureTestTags.COMPACT_EV, SliderBar.spec?.tag)
            assertTrue(SliderBar.quickSwipeActive)
            assertNull(ScrubReadout.activeTag)
            assertTrue(actions.isNotEmpty(), "Horizontal swipe should scrub EV via SliderBar")
            val valueBounds = compose.onNodeWithTag("slider_bar_${CaptureTestTags.COMPACT_EV}_value")
                .assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            val rulerBounds = compose.onNodeWithTag("slider_bar_${CaptureTestTags.COMPACT_EV}_ruler")
                .assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            assertEquals(
                (rulerBounds.left + rulerBounds.right) / 2f,
                (valueBounds.left + valueBounds.right) / 2f,
                3f
            )
            ev.performTouchInput { up() }
            compose.waitForIdle()
            assertNull(SliderBar.spec)
            assertFalse(SliderBar.quickSwipeActive)

            // 3. Disabling both toggles cleanly disables both swipe gestures.
            compose.runOnIdle {
                com.rawr.camera.settings.model.RedesignControlSettings.updateVerticalSwipeQuickScrub(false)
                com.rawr.camera.settings.model.RedesignControlSettings.updateHorizontalSwipeQuickSlider(false)
            }
            compose.waitForIdle()
            actions.clear()
            ev.performTouchInput {
                down(center)
                moveBy(androidx.compose.ui.geometry.Offset(0f, -140f))
                up()
            }
            compose.waitForIdle()
            assertNull(ScrubReadout.activeTag)
            assertTrue(actions.isEmpty())

            ev.performTouchInput {
                down(center)
                moveBy(androidx.compose.ui.geometry.Offset(140f, 0f))
                up()
            }
            compose.waitForIdle()
            assertNull(SliderBar.spec)
            assertTrue(actions.isEmpty())
        } finally {
            SliderBar.close()
            ScrubReadout.activeTag = null
            com.rawr.camera.settings.model.RedesignControlSettings.updateVerticalSwipeQuickScrub(prevVert)
            com.rawr.camera.settings.model.RedesignControlSettings.updateHorizontalSwipeQuickSlider(prevHoriz)
        }
    }

    @Test
    fun upstreamNightFlashCodecAndPeakingIntegrateWithRedesign() {
        val actions = mutableListOf<CaptureAction>()
        var mode by mutableStateOf(CaptureMode.Photo)
        var overlays by mutableStateOf(emptySet<OverlayMode>())
        try {
            com.rawr.camera.night.NightSettings.setMode(false)
            compose.setContent {
                CaptureTheme {
                    androidx.compose.foundation.layout.Column {
                        CaptureTopBar(
                            state = CaptureUiState(
                                capabilities = CaptureFixtures.baseline(),
                                captureMode = mode
                            ),
                            dispatch = { actions += it },
                            onOpenSettings = {}
                        )
                        ModeSelectorStrip(
                            state = CaptureUiState(
                                capabilities = CaptureFixtures.baseline(),
                                captureMode = mode
                            ),
                            dispatch = { actions += it }
                        )
                        ViewfinderQuickPanel(
                            quick = ViewfinderQuickState(eyeControls = true),
                            spotActive = false,
                            onEvent = {},
                            state = CaptureUiState(
                                capabilities = CaptureFixtures.baseline(),
                                armedOverlays = overlays
                            ),
                            dispatch = {
                                if (it is ToggleOverlayArmed) {
                                    overlays = if (it.overlay == OverlayMode.PeakingAlways) {
                                        overlays + OverlayMode.Peaking + OverlayMode.PeakingAlways
                                    } else if (OverlayMode.Peaking in overlays) {
                                        overlays - OverlayMode.Peaking - OverlayMode.PeakingAlways
                                    } else {
                                        overlays + OverlayMode.Peaking
                                    }
                                }
                            },
                            tab = QuickSheetTab.Monitor,
                            onTab = {},
                            onClose = {}
                        )
                    }
                }
            }
            compose.waitForIdle()
            compose.onNodeWithTag(CaptureTestTags.captureMode("Photo")).assertIsDisplayed()
            compose.onNodeWithTag(CaptureTestTags.captureMode("Video")).assertIsDisplayed()
            compose.onNodeWithTag(CaptureTestTags.captureMode("Night")).assertIsDisplayed()
            compose.onNodeWithTag("capture_topbar_flash").assertIsDisplayed()

            // Selecting Night enables Night mode and hides photo flash button.
            compose.onNodeWithTag(CaptureTestTags.captureMode("Night"))
                .performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            assertTrue(com.rawr.camera.night.NightSettings.modeOn.value)
            compose.onNodeWithTag("capture_topbar_flash").assertDoesNotExist()

            // Swiping right from Night returns to Video.
            compose.onNodeWithTag(CaptureTestTags.MODE_SELECTOR).performTouchInput { swipeRight() }
            compose.waitForIdle()
            assertFalse(com.rawr.camera.night.NightSettings.modeOn.value)
            assertTrue(actions.contains(SetCaptureMode(CaptureMode.Video)))

            // Video top bar shows flash/torch pill and codec format picker.
            mode = CaptureMode.Video
            compose.waitForIdle()
            compose.onNodeWithTag("capture_topbar_flash").assertExists()
            compose.onNodeWithTag("topbar_video_codec").assertExists().performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            compose.onNodeWithTag("topbar_video_format_Hevc").assertExists()

            // Monitor tab exposes 3-state peaking + peaking level chip.
            compose.onNodeWithTag(CaptureTestTags.monitorArm("peaking_level")).assertExists()
            val peakingNode = compose.onNodeWithTag(CaptureTestTags.monitorArm("peaking"))
            peakingNode.performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            assertTrue(OverlayMode.Peaking in overlays)
            peakingNode.performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            assertTrue(OverlayMode.PeakingAlways in overlays)
        } finally {
            com.rawr.camera.night.NightSettings.setMode(false)
        }
    }
}
