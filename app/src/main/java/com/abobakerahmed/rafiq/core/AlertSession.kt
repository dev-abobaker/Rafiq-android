package com.abobakerahmed.rafiq.core

import android.content.Context
import android.content.Intent
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.view.KeyEvent

/**
 * One media session for every sound Rafiq makes, held open only while something is sounding.
 *
 * A key event only reaches an activity that has focus. A pre-prayer alert or a salawat can fire while
 * another app is in front or the screen is locked, and then no activity of ours sees the key at all.
 * A media session is what Android routes media and volume keys to in those states, so the session is
 * registered at the shared playback layer and every player inherits it: the adhan and iqama service,
 * the alert service that carries the pre-prayer alert, the salawat, the adhkar, the qiyam, the suhoor
 * tone and the post-adhan duʿa, and the in-app preview.
 *
 * The session is released the moment the last sound stops, so when nothing is playing the keys belong
 * to the phone and Rafiq is not sitting on his volume rocker.
 */
object AlertSession {

    private var session: MediaSession? = null

    /** True while a session is registered, which is exactly while something of ours sounds. */
    val active: Boolean get() = session != null

    fun start(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return
        val app = context.applicationContext
        if (session != null) {
            session?.isActive = true
            return
        }
        val s = runCatching {
            MediaSession(app, "Rafiq").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                        @Suppress("DEPRECATION")
                        val event = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                            ?: return false
                        return answer(app, event.keyCode)
                    }
                })
                setPlaybackState(
                    PlaybackState.Builder()
                        .setActions(
                            PlaybackState.ACTION_STOP or
                                PlaybackState.ACTION_PAUSE or
                                PlaybackState.ACTION_PLAY_PAUSE
                        )
                        .setState(PlaybackState.STATE_PLAYING, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                        .build()
                )
                // The volume keys, taken properly. A session is handed media buttons by default and
                // never the volume keys, so the press went to the system, the panel appeared and
                // the stream moved with nothing of ours reacting. A remote volume provider makes
                // the session the thing the keys adjust: the press arrives here, the phone's own
                // stream is left alone, and the chosen action runs.
                setPlaybackToRemote(object : android.media.VolumeProvider(
                    android.media.VolumeProvider.VOLUME_CONTROL_RELATIVE, 100, 50
                ) {
                    override fun onAdjustVolume(direction: Int) {
                        if (direction == 0) return
                        VolumeActions.handleDirection(app, direction > 0)
                    }
                })
                isActive = true
            }
        }.getOrNull() ?: return
        session = s
        // Volume keys never reach a media session; the stream changing is the only trace of them.
        VolumeWatcher.start(app)
    }

    /** Called wherever a player lets go of the sound: closes the session once nothing is left. */
    fun stopIfSilent() {
        if (VolumeActions.sounding()) return
        stop()
    }

    fun stop() {
        VolumeWatcher.stop()
        val s = session ?: return
        session = null
        runCatching { s.isActive = false }
        runCatching { s.release() }
    }

    /**
     * The keys a session is handed. Volume steps and the stop key go through the same shared handler
     * the screens use, so there is one answer per action, not one per screen.
     */
    private fun answer(context: Context, keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN ->
            VolumeActions.handle(context, keyCode)
        KeyEvent.KEYCODE_MEDIA_STOP, KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK ->
            VolumeActions.stopNow(context)
        else -> false
    }
}
