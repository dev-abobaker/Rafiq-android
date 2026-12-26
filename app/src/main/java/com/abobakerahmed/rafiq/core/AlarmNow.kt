package com.abobakerahmed.rafiq.core

import android.media.AudioManager

/**
 * The ringing alarm or occasion, as the shared volume handler sees it.
 *
 * The alarm screen owns its own player, so the shared handler cannot reach it the way it reaches the
 * services. This is the small bridge: while the screen is ringing it says so, publishes the stream
 * its tone is on, and offers the two things a key may ask of it — be silenced, or be postponed by the
 * minutes configured on that alarm or occasion.
 */
object AlarmNow {

    @Volatile
    var playing: Boolean = false

    /** The stream the ringing tone is actually on, so «مستوى الصوت» moves the right one. */
    @Volatile
    var stream: Int = AudioManager.STREAM_ALARM

    /** Silence it and close the screen, for «إيقاف المنبه». */
    @Volatile
    var silence: (() -> Unit)? = null

    /** Postpone it by its own configured minutes, for «غفوة». */
    @Volatile
    var postpone: (() -> Unit)? = null

    /** Silence it without ending it, for «غفوة» on a sound that has nothing to postpone. */
    @Volatile
    var mute: (() -> Unit)? = null

    fun clear() {
        playing = false
        silence = null
        postpone = null
        mute = null
    }
}
