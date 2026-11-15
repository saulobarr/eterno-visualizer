package com.eterno.visualizer.ui.theme

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Item 541/549 — haptic tokens. Fine and coherent: a light tick for snaps and
 * chips, a confirm for finished actions, a reject for errors. Nothing else in
 * the app calls performHapticFeedback directly.
 */
object EternoHaptics {
    fun tick(view: View) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    fun confirm(view: View) {
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
            else HapticFeedbackConstants.VIRTUAL_KEY)
    }
    fun reject(view: View) {
        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT
            else HapticFeedbackConstants.LONG_PRESS)
    }
}
