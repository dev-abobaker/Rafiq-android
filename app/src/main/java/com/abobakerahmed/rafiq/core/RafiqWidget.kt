package com.abobakerahmed.rafiq.core

import android.content.Context

/**
 * One widget, one drawing path. The settings screen and the schedulers call [refresh] after any
 * change; the row widget redraws every copy it finds on the home screen.
 */
object WidgetRender {

    fun refresh(context: Context) {
        runCatching { RafiqWidgetRow.refresh(context) }
    }
}
