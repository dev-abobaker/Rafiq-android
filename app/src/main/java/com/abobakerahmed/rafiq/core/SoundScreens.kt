package com.abobakerahmed.rafiq.core

import android.content.Context
import android.content.Intent

/**
 * The screens a sound puts on the display — the full-screen adhan and the duʿa after it.
 *
 * «إيقاف المنبه» must leave nothing behind, so stopping a sound closes whatever it opened. The
 * screens listen for this and finish themselves; nothing else about them changes.
 */
object SoundScreens {

    const val ACTION_CLOSE = "com.abobakerahmed.rafiq.CLOSE_SOUND_SCREENS"

    fun close(context: Context) {
        runCatching { context.sendBroadcast(Intent(ACTION_CLOSE)) }
    }
}
