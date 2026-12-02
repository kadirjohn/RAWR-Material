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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import com.rawr.camera.architecture.CaptureAction
import com.rawr.camera.architecture.CloseFocusSelector
import com.rawr.camera.architecture.SetCaptureMode
import com.rawr.camera.architecture.SetTeleZoomMm
import com.rawr.camera.architecture.ToggleMonitorPanel
import com.rawr.camera.fixtures.CaptureFixtures
import com.rawr.camera.model.CaptureControlLayout
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.Orientation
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
            LandscapeLayoutSettings.load(ctx)
            LandscapeLayoutSettings.update(keepBottom)
            CaptureTheme {
                Box(Modifier.width(400.dp).height(800.dp)) {
                    PhysicalCaptureLayout(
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
}
