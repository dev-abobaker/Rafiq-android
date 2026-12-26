package com.abobakerahmed.rafiq

import android.os.Bundle
import androidx.fragment.app.Fragment

/**
 * A page that asks the window to drop the tabs that are not on screen from inside its own start,
 * which is inside the FragmentManager's own dispatch. That is the shape of the call that brought
 * the app down: a tab drop asked for while the manager was already running a transaction.
 */
class DropProbe : Fragment() {
    override fun onStart() {
        super.onStart()
        (activity as? com.abobakerahmed.rafiq.ui.MainActivity)?.dropHiddenTabs()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }
}
