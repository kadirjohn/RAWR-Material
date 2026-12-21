package com.rawr.camera.ui

import android.os.VibrationEffect
import android.os.VibrationAttributes
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import com.rawr.camera.model.CaptureUiState
import com.rawr.camera.model.FocusMode
import com.rawr.camera.model.TargetStatus

internal interface CaptureHaptics {
    fun detent()

    /** Softer detent for editing sliders, which tick far more often than capture controls. */
    fun sliderTick() = detent()

    fun selection()

    fun longPress()

    /** Subtle half-press tactile tick when the finger touches down on the shutter. */
    fun shutterTouch() = sliderTick()

    fun capture()

    fun success()

    fun failure()

    fun focusStart() = selection()
    fun focusSettled() = success()
    fun focusLocked() = longPress()
    fun focusFailed() = failure()
}

private object NoOpCaptureHaptics : CaptureHaptics {
    override fun detent() = Unit

    override fun sliderTick() = Unit

    override fun selection() = Unit

    override fun longPress() = Unit

    override fun shutterTouch() = Unit

    override fun capture() = Unit

    override fun success() = Unit

    override fun failure() = Unit
}

internal val LocalCaptureHaptics = staticCompositionLocalOf<CaptureHaptics> { NoOpCaptureHaptics }

internal class AndroidCaptureHaptics(private val view: View) : CaptureHaptics {
    private val majorTick = SoftTick(view, VibrationEffect.Composition.PRIMITIVE_TICK, .55f)
    override fun detent() = majorTick.perform()

    private val softTick = SoftTick(view, scale = .35f)

    override fun sliderTick() = softTick.perform()

    override fun selection() = perform(HapticFeedbackConstants.CONTEXT_CLICK)

    override fun longPress() = perform(HapticFeedbackConstants.LONG_PRESS)

    // Two-stage mechanical shutter feel: subtle tick on finger-down, crisp click on release capture.
    private val shutterTouchTick = SoftTick(
        view, VibrationEffect.Composition.PRIMITIVE_LOW_TICK, SHUTTER_TOUCH_SCALE, HapticFeedbackConstants.CLOCK_TICK
    )
    private val shutterClick = SoftTick(
        view, VibrationEffect.Composition.PRIMITIVE_CLICK, SHUTTER_CLICK_SCALE, HapticFeedbackConstants.CONTEXT_CLICK
    )

    override fun shutterTouch() = shutterTouchTick.perform()

    override fun capture() = shutterClick.perform()

    override fun success() = perform(HapticFeedbackConstants.CONFIRM)

    override fun failure() = perform(HapticFeedbackConstants.REJECT)

    private val autofocusStart = SoftTick(view, scale = .35f)
    private val autofocusSettled = SoftTick(
        view, VibrationEffect.Composition.PRIMITIVE_CLICK, .45f, HapticFeedbackConstants.CONTEXT_CLICK
    )
    private val autofocusLocked = SoftTick(
        view, VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, .40f, HapticFeedbackConstants.CONFIRM,
        followUp = HapticPulse(VibrationEffect.Composition.PRIMITIVE_CLICK, .68f, 35)
    )
    private val autofocusFailed = SoftTick(
        view, VibrationEffect.Composition.PRIMITIVE_LOW_TICK, .45f, HapticFeedbackConstants.REJECT,
        followUp = HapticPulse(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, .35f, 45)
    )

    override fun focusStart() = autofocusStart.perform()
    override fun focusSettled() = autofocusSettled.perform()
    override fun focusLocked() = autofocusLocked.perform()
    override fun focusFailed() = autofocusFailed.perform()

    private fun perform(type: Int) {
        view.performHapticFeedback(type)
    }
}

/** Subtle half-press tick strength on shutter touch-down. */
private const val SHUTTER_TOUCH_SCALE = 0.38f
/** Strength of the shutter click on release, 0..1 of the motor's CLICK primitive. Lower = softer. */
private const val SHUTTER_CLICK_SCALE = 0.78f
private val TouchVibration = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)

internal data class HapticPulse(val primitive: Int, val scale: Float, val delayMs: Int)

/**
 * One scaled vibration primitive. The default is the low-amplitude tick for dense slider detents.
 * Without primitive support, or with touch feedback off, it falls back to the system effect [fallback].
 */
internal class SoftTick(
    private val view: View,
    primitive: Int = VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
    scale: Float = 0.4f,
    private val fallback: Int = HapticFeedbackConstants.CLOCK_TICK,
    followUp: HapticPulse? = null
) {
    private val vibrator = view.context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    private val effect = vibrator
        ?.takeIf { it.areAllPrimitivesSupported(primitive, followUp?.primitive ?: primitive) }
        ?.let {
            VibrationEffect.startComposition().addPrimitive(primitive, scale).apply {
                if (followUp != null) addPrimitive(followUp.primitive, followUp.scale, followUp.delayMs)
            }.compose()
        }

    fun perform() {
        val effect = effect
        if (effect == null || !view.isHapticFeedbackEnabled) view.performHapticFeedback(fallback)
        else vibrator?.vibrate(effect, TouchVibration)
    }
}

@Composable
internal fun rememberCaptureHaptics(): CaptureHaptics {
    val view = LocalView.current
    return androidx.compose.runtime.remember(view) { AndroidCaptureHaptics(view) }
}

/** Emits only completion/failure feedback; interaction-start haptics stay at gesture sites. */
@Composable
internal fun CaptureStateHaptics(state: CaptureUiState) {
    val haptics = LocalCaptureHaptics.current
    var previousFocus by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(
            state.focus.status
        )
    }
    var previousSpotAe by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(
            state.spotAe.status
        )
    }
    var previousTimerSecond by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Int?>(null) }
    var previousFocusMode by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(state.focus.mode) }

    LaunchedEffect(state.focus.mode) {
        if (state.focus.mode == FocusMode.AfLock && previousFocusMode != FocusMode.AfLock) haptics.focusLocked()
        previousFocusMode = state.focus.mode
    }

    LaunchedEffect(state.focus.status) {
        val next = state.focus.status
        if (next != previousFocus) {
            when (next) {
                // Rawr 17U fork: not during a RACK FOCUS glide - each step settles, and the buzz was heard in the
                // video (vrack2: 22 CONFIRM haptics in a 4 s glide); AF-L already emits focusLocked().
                TargetStatus.Settled -> if (previousFocus == TargetStatus.Settling && state.focus.mode != FocusMode.AfLock && RackFocusState.run == null) haptics.focusSettled()
                TargetStatus.Failed -> haptics.focusFailed()
                else -> Unit
            }
            previousFocus = next
        }
    }

    LaunchedEffect(state.spotAe.status) {
        val next = state.spotAe.status
        if (next != previousSpotAe) {
            when (next) {
                TargetStatus.Settled -> if (previousSpotAe == TargetStatus.Settling) haptics.success()
                TargetStatus.Failed -> haptics.failure()
                else -> Unit
            }
            previousSpotAe = next
        }
    }

    // HDR+ Bracketed: a light tick once the post-shutter frames are in (the user may move).
    var previousBracketDone by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Long?>(null) }
    LaunchedEffect(state.bracketHoldDone) {
        val previous = previousBracketDone
        if (previous != null && state.bracketHoldDone > previous) haptics.sliderTick()
        previousBracketDone = state.bracketHoldDone
    }

    // Self-timer countdown ticks: one detent per whole-second boundary.
    val timerSecond = state.selfTimerRemainingMs?.let { ((it + 999) / 1000).toInt().coerceAtLeast(1) }
    LaunchedEffect(timerSecond) {
        val previous = previousTimerSecond
        if (timerSecond != null && previous != null && timerSecond < previous) {
            haptics.detent()
        }
        previousTimerSecond = timerSecond
    }
}
