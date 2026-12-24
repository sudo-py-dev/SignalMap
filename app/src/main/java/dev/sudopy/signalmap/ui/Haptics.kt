package dev.sudopy.signalmap.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

internal enum class SignalHaptic { Select, ToggleOn, ToggleOff, Confirm }

internal fun View.signalHaptic(event: SignalHaptic = SignalHaptic.Select) {
    val feedback = when (event) {
        SignalHaptic.Select -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK
        SignalHaptic.ToggleOn -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.CLOCK_TICK
        SignalHaptic.ToggleOff -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.TOGGLE_OFF else HapticFeedbackConstants.CLOCK_TICK
        SignalHaptic.Confirm -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
    }
    performHapticFeedback(feedback)
}

internal fun View.signalToggle(enabled: Boolean) {
    signalHaptic(if (enabled) SignalHaptic.ToggleOn else SignalHaptic.ToggleOff)
}
