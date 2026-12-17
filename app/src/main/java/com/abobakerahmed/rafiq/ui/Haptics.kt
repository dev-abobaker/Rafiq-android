package com.abobakerahmed.rafiq.ui

import android.view.View
import android.view.ViewGroup

/**
 * Turns off the system's tap and toggle vibration for a whole view tree.
 *
 * The user asked for no shake on a tap or a switch, so every view is told not to
 * perform haptic feedback. Views added later are covered by calling [off] again.
 */
object Haptics {

    fun off(view: View) {
        view.isHapticFeedbackEnabled = false
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) off(view.getChildAt(index))
        }
    }

    /** Turns haptics off once the tree has been laid out, so late children are covered too. */
    fun offLater(view: View) {
        off(view)
        view.post { off(view) }
    }
}
