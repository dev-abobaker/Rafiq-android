package com.abobakerahmed.rafiq.core

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.KeyEvent
import android.widget.Toast

/**
 * The volume keys, answered for every sound the app makes and with the four actions he defined.
 *
 * - «لا شيء»: the keys change nothing at all — not the sound, not the volume.
 * - «غفوة»: an alarm or an occasion is postponed by the minutes configured on that alarm or occasion;
 *   any other sound is muted.
 * - «إيقاف المنبه»: stops any sound at all — adhan, alarm, occasion, notification, alert, preview.
 * - «مستوى الصوت»: one step on the stream the sound is actually on, whatever that stream is.
 *
 * The same four answers are given whether the key arrives at a screen (foreground) or is only seen as
 * a stream changing under us (another app in front, or the screen locked).
 */
object VolumeActions {

    /** Whether anything of ours is making a sound right now. */
    fun sounding(): Boolean =
        com.abobakerahmed.rafiq.audio.AdhanService.playing ||
            com.abobakerahmed.rafiq.audio.AlertService.playing ||
            PreviewAudio.playing ||
            AlarmNow.playing

    /** The stream the sound in progress is actually on, or -1 when nothing is playing. */
    fun currentStream(): Int = when {
        com.abobakerahmed.rafiq.audio.AdhanService.playing ->
            com.abobakerahmed.rafiq.audio.AdhanService.playingStream
        com.abobakerahmed.rafiq.audio.AlertService.playing ->
            com.abobakerahmed.rafiq.audio.AlertService.playingStream
        PreviewAudio.playing -> PreviewAudio.playingStream
        AlarmNow.playing -> AlarmNow.stream
        else -> -1
    }

    /** A volume key the session's own volume provider was handed, foreground or not. */
    fun handleDirection(context: Context, up: Boolean): Boolean {
        if (!sounding()) return false
        return act(context, up)
    }

    /** A volume key that reached one of our screens. */
    fun handle(context: Context, keyCode: Int): Boolean {
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (!sounding()) return false
        return act(context, up = keyCode == KeyEvent.KEYCODE_VOLUME_UP)
    }

    /**
     * A volume change seen from outside: the system moved a stream because he pressed a key with
     * another app in front or the screen off. The chosen action is applied to the change.
     */
    fun onVolumeChangedOutsideTheApp(context: Context, stream: Int, previous: Int): Boolean {
        if (!sounding()) return false
        return when (Prefs(context).volumeAction) {
            Reminders.VOLUME_NOTHING -> { restore(context, stream, previous); true }
            Reminders.VOLUME_STOP -> { stopEverything(context); true }
            Reminders.VOLUME_SNOOZE -> { snoozeOrMute(context); true }
            Reminders.VOLUME_LEVEL -> true
            else -> false
        }
    }

    private fun act(context: Context, up: Boolean): Boolean {
        val action = Prefs(context).volumeAction
        // A preview answers with its own meaning: «مستوى الصوت» moves the preview's loudness so he
        // can hear the difference, not the phone's stream. The page sets this when it starts one.
        val preview = PreviewAudio.onVolumeKey
        if (PreviewAudio.playing && preview != null && action != Reminders.VOLUME_NOTHING) {
            preview(action, up)
            return true
        }
        return when (action) {
            // The key is taken and nothing happens: not the sound, not the volume.
            Reminders.VOLUME_NOTHING -> true
            Reminders.VOLUME_STOP -> { stopEverything(context); true }
            Reminders.VOLUME_SNOOZE -> { snoozeOrMute(context); true }
            Reminders.VOLUME_LEVEL -> {
                val stream = currentStream().let { if (it < 0) AudioManager.STREAM_ALARM else it }
                step(context, up, stream)
                true
            }
            // MUTE and IGNORE are leftovers that the four choices replaced; they act on nothing.
            else -> false
        }
    }

    /** «إيقاف المنبه»: everything of ours that is making a sound stops. */
    private fun stopEverything(context: Context) {
        if (PreviewAudio.playing) PreviewAudio.stop()
        // The alarm's screen disappears and the sound with it, the way it does on his phone.
        if (AlarmNow.playing) AlarmNow.silence?.invoke()
        // Any screen a sound put on the display goes with the sound.
        SoundScreens.close(context)
        if (com.abobakerahmed.rafiq.audio.AdhanService.playing) {
            com.abobakerahmed.rafiq.audio.AdhanService.stopNow(context)
        }
        if (com.abobakerahmed.rafiq.audio.AlertService.playing) {
            runCatching {
                context.startService(
                    Intent(context, com.abobakerahmed.rafiq.audio.AlertService::class.java)
                        .setAction(com.abobakerahmed.rafiq.audio.AlertService.ACTION_STOP)
                )
            }
        }
        AlertSession.stopIfSilent()
    }

    /**
     * «غفوة»: an alarm or an occasion is postponed by its own configured minutes. Every other sound
     * has nothing to postpone, so it is muted instead — silenced where it plays, and left for him to
     * dismiss rather than being turned into a stop.
     */
    private fun snoozeOrMute(context: Context) {
        if (AlarmNow.playing) {
            val postpone = AlarmNow.postpone
            if (postpone != null) { postpone.invoke(); return }
            // Nothing to postpone on this sound: it is muted, and its notification is left for him.
            AlarmNow.mute?.let { it(); return }
        }
        if (com.abobakerahmed.rafiq.audio.AdhanService.playing) {
            runCatching {
                context.startService(
                    Intent(context, com.abobakerahmed.rafiq.audio.AdhanService::class.java)
                        .setAction(com.abobakerahmed.rafiq.audio.AdhanService.ACTION_MUTE)
                )
            }
        }
        if (com.abobakerahmed.rafiq.audio.AlertService.playing) {
            runCatching {
                context.startService(
                    Intent(context, com.abobakerahmed.rafiq.audio.AlertService::class.java)
                        .setAction(com.abobakerahmed.rafiq.audio.AlertService.ACTION_MUTE)
                )
            }
        }
        if (PreviewAudio.playing) PreviewAudio.mute()
    }

    /** The stop key of a media session: a media button is not a volume step. */
    fun stopNow(context: Context): Boolean {
        if (!sounding()) return false
        stopEverything(context)
        return true
    }

    /** One step on the stream the sound is really on, the way the phone's own alarms answer. */
    private fun step(context: Context, up: Boolean, stream: Int) {
        runCatching {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max: Int = audio.getStreamMaxVolume(stream)
            val next: Int = (audio.getStreamVolume(stream) + if (up) 1 else -1).coerceIn(0, max)
            audio.setStreamVolume(stream, next, 0)
            Toast.makeText(
                context,
                context.getString(com.abobakerahmed.rafiq.R.string.volume_level_now, next, max),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    /** «لا شيء»: a volume the system moved while we were sounding is put back as it was. */
    private fun restore(context: Context, stream: Int, previous: Int) {
        runCatching {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (audio.getStreamVolume(stream) != previous) audio.setStreamVolume(stream, previous, 0)
        }
    }
}
