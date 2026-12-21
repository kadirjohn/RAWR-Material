package com.rawr.camera.settings.ui

import com.rawr.camera.i18n.tr
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.*
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.automirrored.rounded.ArrowBack
import com.rawr.camera.ui.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import com.rawr.camera.ui.snappySpring
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rawr.camera.settings.architecture.*
import com.rawr.camera.settings.model.*

@Composable
fun SettingsRoute(
    controller: SettingsController,
    onExitSettings: () -> Unit,
    onImportLut: (String?) -> Unit = {},
    onImportGpuDriver: () -> Unit = {},
    onPickSaveDirectory: () -> Unit = {},
    onExportDiagnosticsBundle: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onRequestSaveNotificationPermission: () -> Unit = {},
    lensHardware: LensHardware = LensHardware.None
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val haptics = rememberSettingsHaptics()
    CompositionLocalProvider(LocalSettingsHaptics provides haptics, LocalLensHardware provides lensHardware) {
        SettingsScreen(
            state = state,
            dispatch = controller::dispatch,
            onExitSettings = onExitSettings,
            onImportLut = onImportLut,
            onImportGpuDriver = onImportGpuDriver,
            onPickSaveDirectory = onPickSaveDirectory,
            onExportDiagnosticsBundle = onExportDiagnosticsBundle,
            onExportBackup = onExportBackup,
            onImportBackup = onImportBackup,
            onRequestSaveNotificationPermission = onRequestSaveNotificationPermission
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    dispatch: SettingsDispatch,
    modifier: Modifier = Modifier,
    handleBack: Boolean = true,
    embedded: Boolean = false,
    onExitSettings: () -> Unit = {},
    onImportLut: (String?) -> Unit = {},
    onImportGpuDriver: () -> Unit = {},
    onPickSaveDirectory: () -> Unit = {},
    onExportDiagnosticsBundle: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onRequestSaveNotificationPermission: () -> Unit = {}
) {
    val presentation = state.presentation
    val page = SettingsPageEntry(presentation.destination, presentation.backStack.size)
    val previous = SettingsPageEntry(SettingsReducer.backDestination(presentation), (page.depth - 1).coerceAtLeast(0))
    val pageTransition = updateTransition(page, label = "settings navigation")
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    val completion = remember { Animatable(0f) }
    var swipeSign by remember { mutableFloatStateOf(1f) }
    var dragShiftY by remember { mutableFloatStateOf(0f) }
    var gesturePage by remember { mutableStateOf<SettingsPageEntry?>(null) }
    var committedPage by remember { mutableStateOf<SettingsPageEntry?>(null) }
    var completingBack by remember { mutableStateOf(false) }
    LaunchedEffect(pageTransition.currentState, pageTransition.targetState, committedPage) {
        if (committedPage != null &&
            pageTransition.currentState == pageTransition.targetState &&
            pageTransition.currentState != committedPage
        ) {
            committedPage = null
            gesturePage = null
            completingBack = false
            progress.snapTo(0f)
            completion.snapTo(0f)
        }
    }
    LaunchedEffect(page) {
        if (!completingBack && committedPage == null && gesturePage != null && gesturePage != page) {
            gesturePage = null
            progress.snapTo(0f)
            completion.snapTo(0f)
        }
    }
    val scrollMemory = remember { SettingsScrollMemory() }
    val highlight = remember { SettingsHighlight() }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val navigateUp = {
        if (page.destination == SettingsDestination.Home) onExitSettings()
        else dispatch.invoke(NavigateBack)
    }

    BackHandler(
        enabled = embedded && handleBack && page.destination == SettingsDestination.Home && presentation.pendingReset == null,
        onBack = onExitSettings
    )
    PredictiveBackHandler(
        enabled = handleBack && page.destination != SettingsDestination.Home && presentation.pendingReset == null
    ) { events ->
        if (completingBack) return@PredictiveBackHandler
        committedPage = null
        var hadProgress = false
        var initialTouchY: Float? = null
        try {
            events.collect { event ->
                if (gesturePage != page) {
                    progress.snapTo(0f)
                    dragShiftY = 0f
                    initialTouchY = event.touchY
                } else if (initialTouchY == null) {
                    initialTouchY = event.touchY
                }
                gesturePage = page
                swipeSign = if (event.swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                val p = event.progress.coerceIn(0f, 1f)
                if (p > 0.01f) hadProgress = true
                dragShiftY = ((event.touchY - (initialTouchY ?: event.touchY)) * .2f).coerceIn(-64f, 64f)
                progress.snapTo(p)
            }
            if (gesturePage == page && hadProgress) {
                completingBack = true
                completion.animateTo(
                    1f,
                    tween(
                        durationMillis = 190,
                        easing = FastOutLinearInEasing
                    )
                )
                committedPage = page
            } else {
                gesturePage = null
                dragShiftY = 0f
                progress.snapTo(0f)
                completion.snapTo(0f)
            }
            dispatch.invoke(NavigateBack)
        } catch (canceled: CancellationException) {
            scope.launch {
                completingBack = false
                committedPage = null
                completion.snapTo(0f)
                dragShiftY = 0f
                progress.animateTo(0f, snappySpring())
                if (gesturePage == page) gesturePage = null
            }
            throw canceled
        }
    }

    val renderPage: @Composable (SettingsDestination, Boolean) -> Unit = { destination, active ->
        SettingsDestinationPage(
            destination = destination,
            embedded = embedded,
            onUp = {
                if (destination is SettingsDestination.LensEditor && backDispatcher != null && handleBack) {
                    backDispatcher.onBackPressed()
                } else {
                    navigateUp()
                }
            },
            scrollMemory = scrollMemory,
            highlight = if (active) highlight else null
        ) {
            when (destination) {
                SettingsDestination.Home -> {
                    SettingsHome(dispatch, searchQuery, hasChosenLut = state.values.selectedLutProfile() != null) { searchQuery = it }
                }

                is SettingsDestination.Section -> {
                    SettingsSectionContent(
                        state,
                        destination.section,
                        dispatch,
                        onImportLut,
                        onImportGpuDriver,
                        onPickSaveDirectory,
                        onExportDiagnosticsBundle,
                        onExportBackup,
                        onImportBackup,
                        onRequestSaveNotificationPermission
                    )
                }

                is SettingsDestination.ChoiceSelector -> ChoiceSelectorScreen(state, destination.kind, dispatch)
                is SettingsDestination.FilmSimSubPage -> FilmSimSubPageScreen(state, destination.section, dispatch)
                is SettingsDestination.FilmSimDetailPage -> FilmSimDetailScreen(state, destination.detail, dispatch)
                is SettingsDestination.LensEditor -> LensEditorScreen(state, destination.lensName, dispatch, active)
            }
        }
    }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val gestureUnderlayActive = gesturePage == page || (committedPage != null && committedPage != page)
        if (gestureUnderlayActive) {
            val underlayDest = if (committedPage != null && committedPage != page) page.destination else previous.destination
            val finish = completion.value.coerceIn(0f, 1f)
            val drag = progress.value.coerceIn(0f, 1f)
            Box(
                Modifier.fillMaxSize().clearAndSetSemantics { hideFromAccessibility() }.graphicsLayer {
                    val underlaySettle = (drag * .35f + (1f - drag * .35f) * finish).coerceIn(0f, 1f)
                    scaleX = .95f + underlaySettle * .05f
                    scaleY = scaleX
                    translationX = -swipeSign * (1f - finish) * (1f - drag * .4f) * 12.dp.toPx()
                }
            ) { renderPage(underlayDest, false) }
            val scrimAlpha = (.36f * (.55f + drag * .45f) * (1f - finish)).coerceIn(0f, .36f)
            if (scrimAlpha > 0f) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrimAlpha)))
            }
        }
        pageTransition.AnimatedContent(
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                if (committedPage != null) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val direction = if (targetState.depth > initialState.depth) 1 else -1
                    (slideInHorizontally(tween(210, delayMillis = 60, easing = FastOutSlowInEasing)) { direction * it / 6 } +
                        fadeIn(tween(170, delayMillis = 60, easing = LinearOutSlowInEasing))) togetherWith
                        (slideOutHorizontally(tween(120, easing = FastOutLinearInEasing)) { -direction * it / 8 } +
                            fadeOut(tween(80, easing = FastOutLinearInEasing)))
                }
            }
        ) { entry ->
            val active = entry == page
            val followingGesture = entry == gesturePage
            val gestureBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                alpha = .28f * (1f - completion.value.coerceIn(0f, 1f))
            )
            Box(
                Modifier.fillMaxSize()
                    .then(if (active) Modifier else Modifier.clearAndSetSemantics { hideFromAccessibility() })
                    .graphicsLayer {
                        val finish = if (followingGesture) completion.value.coerceIn(0f, 1f) else 0f
                        val amount = if (followingGesture) progress.value else 0f
                        val gestureActive = followingGesture && (amount > 0f || finish > 0f)
                        alpha = when {
                            entry == committedPage -> 0f
                            gestureActive -> (1f - finish * 1.2f).coerceIn(0f, 1f)
                            else -> 1f
                        }
                        if (gestureActive) {
                            val dragScale = 1f - amount * .10f
                            val exitScale = dragScale * (1f - finish * .10f)
                            scaleX = exitScale
                            scaleY = exitScale
                            val dragX = swipeSign * amount * 24.dp.toPx()
                            translationX = dragX + swipeSign * finish * 64.dp.toPx()
                            translationY = dragShiftY * (1f - finish)
                            shape = RoundedCornerShape((amount * 28f + finish * 4f).coerceAtMost(28f).dp)
                            shadowElevation = (16.dp * (1f - finish)).toPx()
                            clip = true
                        } else {
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            translationY = 0f
                            shadowElevation = 0f
                            clip = false
                        }
                    }
                    .then(
                        if (followingGesture && (progress.value > 0f || completion.value > 0f)) {
                            Modifier.border(
                                1.dp,
                                gestureBorderColor,
                                RoundedCornerShape((progress.value * 28f + completion.value * 4f).coerceAtMost(28f).dp)
                            )
                        } else {
                            Modifier
                        }
                    )
            ) { renderPage(entry.destination, active) }
        }
    }

    presentation.pendingReset?.let { target -> ResetConfirmation(target, dispatch) }
}

private data class SettingsPageEntry(val destination: SettingsDestination, val depth: Int)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsDestinationPage(
    destination: SettingsDestination,
    embedded: Boolean,
    onUp: () -> Unit,
    scrollMemory: SettingsScrollMemory,
    highlight: SettingsHighlight?,
    content: @Composable () -> Unit
) {
    val isRextone = (destination as? SettingsDestination.Section)?.section == SettingsSection.Rextone
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.fillMaxSize().then(if (isRextone) Modifier else Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = if (embedded) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
        topBar = {
            // Rextone has its own header with back and the look's name.
            if (!isRextone) {
                LargeTopAppBar(
                    title = { Text(tr(destinationTitle(destination))) },
                    scrollBehavior = scrollBehavior,
                    windowInsets = if (embedded) WindowInsets(0) else TopAppBarDefaults.windowInsets,
                    navigationIcon = {
                        IconButton(onClick = onUp, modifier = Modifier.testTag(SettingsTestTags.TOPBAR_BACK)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back"))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            }
        }
    ) { padding ->
        val key = settingsDestinationKey(destination)
        Box(
            Modifier.fillMaxSize().padding(padding).testTag(key),
            contentAlignment = Alignment.TopCenter
        ) {
            CompositionLocalProvider(
                LocalSettingsScrollSession provides SettingsScrollSession(key, scrollMemory),
                LocalSettingsHighlight provides highlight,
                content = content
            )
        }
    }
}

private fun settingsDestinationKey(destination: SettingsDestination): String = when (destination) {
    SettingsDestination.Home -> "home"
    is SettingsDestination.Section -> "section:${destination.section.name}"
    is SettingsDestination.ChoiceSelector -> "selector:${destination.kind.name}"
    is SettingsDestination.FilmSimSubPage -> "filmsim:${destination.section.name}"
    is SettingsDestination.FilmSimDetailPage -> "filmdetail:${destination.detail.name}"
    is SettingsDestination.LensEditor -> "lens:${destination.lensName.orEmpty()}"
}

private fun destinationTitle(destination: SettingsDestination): String = when (destination) {
    SettingsDestination.Home -> "Settings"
    is SettingsDestination.Section -> destination.section.title
    is SettingsDestination.ChoiceSelector -> selectorTitle(destination.kind)
    is SettingsDestination.FilmSimSubPage -> destination.section.title
    is SettingsDestination.FilmSimDetailPage -> destination.detail.title
    is SettingsDestination.LensEditor -> destination.lensName?.let { "${tr("Lens")} $it" } ?: "New lens"
}

@Composable
private fun SettingsHome(
    dispatch: SettingsDispatch,
    searchQuery: String,
    hasChosenLut: Boolean,
    onSearchQueryChange: (String) -> Unit
) {
    val gripContext = androidx.compose.ui.platform.LocalContext.current
    val gripAttached = androidx.compose.runtime.remember {
        com.rawr.camera.integration.GripUsbReader.attached(gripContext)
    }
    // Rawr 17U fork: grouped by what the user wants to do. Photo, Look, RAW development and System are hubs
    // (SettingsHubs.kt) linking to Ed's pages; Video, Display & Control and Lenses open their page directly.
    val entries =
        listOf(
            SettingsHomeEntry(SettingsSection.PhotoHub, Icons.Rounded.CameraAlt, "Photo", "Capture, multiframe, DNG, JPEG"),
            SettingsHomeEntry(SettingsSection.LookHub, Icons.Rounded.Tune, "Look", "Tone & colour, film simulation, dynamic range, LUT"),
            SettingsHomeEntry(SettingsSection.RawHub, Icons.Rounded.Image, "RAW development", "Demosaic, denoise, sharpening, lens corrections, Renderer"),
            SettingsHomeEntry(SettingsSection.VideoEncoder, Icons.Rounded.Videocam, "Video", "Encoder, format and bitrate"),
            SettingsHomeEntry(SettingsSection.DisplayControls, Icons.Rounded.Tune, "Display & Control", "Display, controls (zoom, focus, remote), style"),
            SettingsHomeEntry(SettingsSection.Lens, Icons.Rounded.CameraAlt, "Lenses", "The lens buttons and each lens's setup"),
            SettingsHomeEntry(SettingsSection.SystemHub, Icons.Rounded.Tune, "System", "Storage, language, experimental, debug, backup"),
            SettingsHomeEntry(SettingsSection.About, Icons.Rounded.Info, "About", "Version, credits, licences")
        ) + listOfNotNull(
            // Rawr 17U fork: a shortcut to the grip's page while a Photography Kit grip is attached.
            if (gripAttached) {
                SettingsHomeEntry(SettingsSection.PhotographyKit, Icons.Rounded.CameraAlt, "Photography Kit", "What the grip's dial and buttons do")
            } else {
                null
            }
        ) + listOf(
            SettingsHomeEntry(SettingsSection.RedesignToggles, Icons.Rounded.Tune, "RAWR Material toggles", "Camera controls, layout switcher & gesture previews")
        )
    SettingsPageContainer(testTag = SettingsTestTags.SCREEN_HOME) {
        SettingsSearchField(searchQuery, onSearchQueryChange)
        if (searchQuery.isNotBlank()) {
            SettingsSearchResults(searchQuery, dispatch, hasChosenLut)
            return@SettingsPageContainer
        }
        SettingsGroup {
            entries.forEachIndexed { index, entry ->
                SettingsRow(
                    title = entry.title,
                    value = entry.summary,
                    leadingIcon = entry.icon,
                    testTag = SettingsTestTags.homeEntry(entry.section.name),
                    onClick = { dispatch.invoke(OpenSection(entry.section)) }
                )
                if (index != entries.lastIndex) SettingDivider()
            }
        }
    }
}

private data class SettingsHomeEntry(
    val section: SettingsSection,
    val icon: ImageVector,
    val title: String,
    val summary: String
)

@Composable
private fun ResetConfirmation(target: ResetTarget, dispatch: SettingsDispatch) {
    AlertDialog(
        onDismissRequest = { dispatch.invoke(DismissReset) },
        title = { Text(tr(resetTitle(target))) },
        text = { Text(tr("Reset to defaults?")) },
        confirmButton = { TextButton(onClick = { dispatch.invoke(ConfirmReset(target)) }) { Text(tr("Reset")) } },
        dismissButton = { TextButton(onClick = { dispatch.invoke(DismissReset) }) { Text(tr("Cancel")) } }
    )
}

private fun resetTitle(target: ResetTarget): String = when (target) {
    ResetTarget.ExposureTonality -> "Reset Exposure & Tonality?"
    ResetTarget.Color -> "Reset Color?"
    ResetTarget.Output -> "Reset Output?"
    ResetTarget.AllImageTone -> "Reset all Image / Tone?"
}
