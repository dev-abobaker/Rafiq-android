package com.abobakerahmed.rafiq.core

import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings

/**
 * Watches the volume keys when the app is not in front.
 *
 * A media session is handed media buttons — play, pause, stop — but never the volume keys: those are
 * the system's, and with another app in front, or the screen off, the phone changes a stream and no
 * key event ever reaches Rafiq. That is why a volume press did nothing to an alert playing in the
 * background even though the session was there.
 *
 * The one thing an app can see in that state is the result: the stream's volume changing. So while
 * any of our sounds is playing the four streams a prayer alert can land on are watched, and a change
 * in any of them is taken as the volume key being pressed and answered with the action he chose.
 * Nothing is watched while the app is silent, so his volume rocker is his own the rest of the time.
 */
object VolumeWatcher {

    /** The four streams a prayer alert can land on, each with the settings key that backs it. */
    private val streams = linkedMapOf(
        AudioManager.STREAM_ALARM to "volume_alarm",
        AudioManager.STREAM_NOTIFICATION to "volume_notification",
        AudioManager.STREAM_RING to "volume_ring",
        AudioManager.STREAM_MUSIC to "volume_music"
    )

    private var observer: ContentObserver? = null
    private var app: Context? = null
    private val last = HashMap<Int, Int>()

    /** True while the streams are being watched, which is exactly while something sounds. */
    val active: Boolean get() = observer != null

    fun start(context: Context) {
        if (observer != null) return
        val ctx = context.applicationContext
        val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        for (stream in streams.keys) last[stream] = runCatching { audio.getStreamVolume(stream) }.getOrDefault(0)
        val o = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                val now = app ?: return
                val am = now.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
                for (stream in streams.keys) {
                    val value = runCatching { am.getStreamVolume(stream) }.getOrDefault(last[stream] ?: 0)
                    val before = last[stream] ?: value
                    if (value != before) {
                        last[stream] = value
                        VolumeActions.onVolumeChangedOutsideTheApp(now, stream, before)
                    }
                }
            }
        }
        for ((_, key) in streams) {
            runCatching {
                ctx.contentResolver.registerContentObserver(Settings.System.getUriFor(key), false, o)
            }
        }
        app = ctx
        observer = o
    }

    fun stop() {
        val o = observer ?: return
        observer = null
        runCatching { app?.contentResolver?.unregisterContentObserver(o) }
        app = null
        last.clear()
    }
}
