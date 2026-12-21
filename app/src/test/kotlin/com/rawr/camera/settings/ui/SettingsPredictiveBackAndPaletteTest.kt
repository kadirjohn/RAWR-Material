package com.rawr.camera.settings.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.rawr.camera.registerComposeTestActivity
import com.rawr.camera.settings.architecture.PersistentSettingsController
import com.rawr.camera.settings.fixtures.SettingsFixtures
import com.rawr.camera.settings.model.SettingsDestination
import com.rawr.camera.settings.model.SettingsSection
import com.rawr.camera.settings.preferences.BackupSection
import com.rawr.camera.ui.CapturePalette
import com.rawr.camera.ui.ThemePreset
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp")
class SettingsPredictiveBackAndPaletteTest {
    init { registerComposeTestActivity() }

    @get:Rule
    val compose = createComposeRule()

    @After
    fun tearDown() {
        CapturePalette.selectPreset(ThemePreset.Leica)
        CapturePalette.updateDynamicColors(false)
    }

    @Test
    fun predictiveBackMidGestureCancelKeepsDestinationAndCompleteReturnsHome() {
        val controller = PersistentSettingsController(SettingsFixtures.initialState(fullySupported = true))
        var backDispatcher: androidx.activity.OnBackPressedDispatcher? = null
        var exited = false
        compose.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            SettingsTheme {
                SettingsRoute(
                    controller = controller,
                    onExitSettings = { exited = true }
                )
            }
        }
        compose.waitForIdle()
        // Navigate Home -> DisplayControls -> Control Style
        compose.onNodeWithTag(SettingsTestTags.homeEntry(SettingsSection.DisplayControls.name)).performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.row("DisplayControls", "control_style")).performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals(SettingsDestination.Section(SettingsSection.ControlStyle), controller.state.value.presentation.destination)

        // Start predictive back gesture, progress halfway, then cancel -> stays on ControlStyle
        compose.runOnUiThread {
            val d = backDispatcher!!
            d.dispatchOnBackStarted(BackEventCompat(0f, 300f, 0f, BackEventCompat.EDGE_LEFT))
            d.dispatchOnBackProgressed(BackEventCompat(24f, 300f, 0.45f, BackEventCompat.EDGE_LEFT))
            d.dispatchOnBackCancelled()
        }
        compose.mainClock.advanceTimeBy(350)
        compose.waitForIdle()
        assertEquals(SettingsDestination.Section(SettingsSection.ControlStyle), controller.state.value.presentation.destination)
        compose.onNodeWithTag(SettingsTestTags.sectionRoot("ControlStyle")).assertIsDisplayed()

        // Complete predictive back gesture twice -> returns to Home without exiting
        compose.runOnUiThread<Unit> {
            val d = backDispatcher!!
            d.dispatchOnBackStarted(BackEventCompat(0f, 300f, 0f, BackEventCompat.EDGE_LEFT))
            d.dispatchOnBackProgressed(BackEventCompat(48f, 300f, 0.7f, BackEventCompat.EDGE_LEFT))
            d.onBackPressed()
        }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals(SettingsDestination.Section(SettingsSection.DisplayControls), controller.state.value.presentation.destination)

        compose.onNodeWithTag(SettingsTestTags.TOPBAR_BACK).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals(SettingsDestination.Home, controller.state.value.presentation.destination)
        compose.onNodeWithTag(SettingsTestTags.sectionRoot("ControlStyle")).assertDoesNotExist()
        assertFalse(exited)
    }

    @Test
    fun topBarBackFromNestedLensSectionClearsChildPageCleanly() {
        val controller = PersistentSettingsController(SettingsFixtures.initialState(fullySupported = true))
        compose.setContent {
            SettingsTheme {
                SettingsRoute(
                    controller = controller,
                    onExitSettings = {}
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.homeEntry(SettingsSection.Lens.name)).performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals(SettingsDestination.Section(SettingsSection.Lens), controller.state.value.presentation.destination)

        compose.onNodeWithTag(SettingsTestTags.TOPBAR_BACK).performClick()
        // At 75ms (mid-exit), sequential Shared-Axis-X has faded out the old page cleanly before Home fades in.
        compose.mainClock.advanceTimeBy(75)
        compose.mainClock.advanceTimeBy(225)
        compose.waitForIdle()
        assertEquals(SettingsDestination.Home, controller.state.value.presentation.destination)
        compose.onNodeWithTag(SettingsTestTags.sectionRoot("Lens")).assertDoesNotExist()
    }

    @Test
    fun embeddedSettingsHomeBackExitsToViewfinder() {
        val controller = PersistentSettingsController(SettingsFixtures.initialState(fullySupported = true))
        var backDispatcher: androidx.activity.OnBackPressedDispatcher? = null
        var exited = false
        compose.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            SettingsTheme {
                val state by controller.state.collectAsState()
                SettingsScreen(
                    state = state,
                    dispatch = controller::dispatch,
                    embedded = true,
                    onExitSettings = { exited = true }
                )
            }
        }
        compose.waitForIdle()
        compose.runOnUiThread { backDispatcher!!.onBackPressed() }
        compose.waitForIdle()
        assertTrue(exited)
    }

    @Test
    fun searchOpensControlStyleAndActivatesMonetPreset() {
        val controller = PersistentSettingsController(SettingsFixtures.initialState(fullySupported = true))
        compose.setContent {
            SettingsTheme {
                SettingsRoute(
                    controller = controller,
                    onExitSettings = {}
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.row("Home", "search"))
            .performTextInput("Follow system colors")
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.row("Search", "result_0"))
            .performScrollTo()
            .performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals(SettingsDestination.Section(SettingsSection.ControlStyle), controller.state.value.presentation.destination)

        compose.onNodeWithTag(SettingsTestTags.row("ControlStyle", "follow_system_colors"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertTrue(CapturePalette.dynamicColors)
        assertTrue(CapturePalette.isMonetActive)

        compose.onNodeWithTag(SettingsTestTags.row("ControlStyle", "follow_system_colors"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertFalse(CapturePalette.dynamicColors)

        compose.onNodeWithTag(SettingsTestTags.row("ControlStyle", "theme_monet"))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        assertEquals(ThemePreset.Monet, CapturePalette.preset)
        assertTrue(CapturePalette.isMonetActive)
    }

    @Test
    fun backupDialogSectionsAndRestoreListRespondToSelection() {
        var chosenSections: Set<BackupSection>? = null
        var chosenFile: String? = null
        var activeDialog by mutableStateOf<BackupDialog?>(
            BackupDialog.Sections(
                title = "Back up settings",
                confirm = "Export",
                offered = BackupSection.entries.take(2),
                onCancel = {},
                onChosen = { chosenSections = it }
            )
        )
        compose.setContent {
            SettingsTheme {
                activeDialog?.let { dlg ->
                    BackupDialogContent(dialog = dlg, onClose = { activeDialog = null })
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.row("Backup", "confirm_dialog")).performClick()
        compose.waitForIdle()
        assertTrue(chosenSections?.isNotEmpty() == true)

        activeDialog = BackupDialog.RestoreList(
            files = listOf(Triple("rawr-backup-2026.json", 1234L, android.net.Uri.EMPTY)),
            onChosen = { name, _ -> chosenFile = name }
        )
        compose.waitForIdle()
        compose.onNodeWithTag(SettingsTestTags.row("Backup", "file_0")).performClick()
        compose.waitForIdle()
        assertEquals("rawr-backup-2026.json", chosenFile)
    }

    @Test
    fun redesignTogglesAtBottomOfSettingsOpensCameraControlsAndGestureMockupSheets() {
        val prevVert = com.rawr.camera.settings.model.RedesignControlSettings.verticalSwipeQuickScrub
        val prevHoriz = com.rawr.camera.settings.model.RedesignControlSettings.horizontalSwipeQuickSlider
        com.rawr.camera.settings.model.RedesignControlSettings.updateVerticalSwipeQuickScrub(true)
        com.rawr.camera.settings.model.RedesignControlSettings.updateHorizontalSwipeQuickSlider(true)
        val controller = PersistentSettingsController(SettingsFixtures.initialState(fullySupported = true))
        try {
            compose.setContent {
                SettingsTheme {
                    SettingsRoute(controller = controller, onExitSettings = {})
                }
            }
            compose.waitForIdle()

            // Redesign toggles appears at the bottom of Settings Home, below About.
            val redesignNode = compose.onNodeWithTag(SettingsTestTags.homeEntry(SettingsSection.RedesignToggles.name))
                .performScrollTo()
            val aboutBounds = compose.onNodeWithTag(SettingsTestTags.homeEntry(SettingsSection.About.name))
                .fetchSemanticsNode().boundsInRoot
            val redesignBounds = redesignNode.fetchSemanticsNode().boundsInRoot
            assertTrue(redesignBounds.top >= aboutBounds.bottom - 2f)

            redesignNode.performClick()
            compose.mainClock.advanceTimeBy(350)
            compose.waitForIdle()
            assertEquals(SettingsDestination.Section(SettingsSection.RedesignToggles), controller.state.value.presentation.destination)

            // Open Camera controls subpage
            compose.onNodeWithTag(SettingsTestTags.row("RedesignToggles", "camera_controls")).performClick()
            compose.mainClock.advanceTimeBy(350)
            compose.waitForIdle()
            assertEquals(SettingsDestination.Section(SettingsSection.RedesignCameraControls), controller.state.value.presentation.destination)

            val vertRowTag = SettingsTestTags.row("RedesignCameraControls", "vertical_swipe")
            val horizRowTag = SettingsTestTags.row("RedesignCameraControls", "horizontal_swipe")

            // Toggle switches on/off
            compose.onNodeWithTag(vertRowTag).performClick()
            compose.waitForIdle()
            assertFalse(com.rawr.camera.settings.model.RedesignControlSettings.verticalSwipeQuickScrub)

            compose.onNodeWithTag(horizRowTag).performClick()
            compose.waitForIdle()
            assertFalse(com.rawr.camera.settings.model.RedesignControlSettings.horizontalSwipeQuickSlider)

            // Info buttons open animated gesture mockup ModalBottomSheets
            compose.onNodeWithTag("${vertRowTag}_info").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("redesign_gesture_sheet_VerticalScrub").assertIsDisplayed()
            compose.onNodeWithTag("redesign_gesture_mockup_VerticalScrub").assertIsDisplayed()
            compose.onNodeWithTag("redesign_gesture_sheet_dismiss").performClick()
            compose.waitForIdle()

            compose.onNodeWithTag("${horizRowTag}_info").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("redesign_gesture_sheet_HorizontalSlider").assertIsDisplayed()
            compose.onNodeWithTag("redesign_gesture_mockup_HorizontalSlider").assertIsDisplayed()
            compose.onNodeWithTag("redesign_gesture_sheet_dismiss").performClick()
            compose.waitForIdle()
        } finally {
            com.rawr.camera.settings.model.RedesignControlSettings.updateVerticalSwipeQuickScrub(prevVert)
            com.rawr.camera.settings.model.RedesignControlSettings.updateHorizontalSwipeQuickSlider(prevHoriz)
        }
    }
}
