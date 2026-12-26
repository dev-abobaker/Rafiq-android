package com.abobakerahmed.rafiq.audio

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.abobakerahmed.rafiq.core.AlertSession
import com.abobakerahmed.rafiq.core.Notifications
import com.abobakerahmed.rafiq.core.Prayer
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.SoundStore

/**
 * Plays the adhan to the end as an alarm-stream sound in a foreground service.
 *
 * Holds a wake lock and audio focus for the whole recording, ignores focus changes
 * rather than letting another app cut the call short, and stops only when the recording
 * finishes or the user presses stop.
 */
class AdhanService : Service() {

    companion object {
        const val ACTION_PLAY = "com.abobakerahmed.rafiq.PLAY"
        const val ACTION_STOP = "com.abobakerahmed.rafiq.STOP"

        /** True while this service is making a sound: the volume keys ask this before acting. */
        @Volatile
        var playing: Boolean = false
            private set

        fun setPlaying(value: Boolean) { playing = value }

        /** The stream this sound is actually on, for «مستوى الصوت». */
        @Volatile
        var playingStream: Int = android.media.AudioManager.STREAM_ALARM
            private set

        fun setStream(value: Int) { playingStream = value }

        const val ACTION_MUTE = "com.abobakerahmed.rafiq.ADHAN_MUTE"
        const val EXTRA_PRAYER = "prayer"
        const val EXTRA_AT_TEXT = "at_text"
        const val EXTRA_SOUND = "sound"
        const val ACTION_DUA_ON = "com.abobakerahmed.rafiq.DUA_ON"

        /** How long the dua stays on the full screen after the adhan when no dua sound is set. */
        private const val DUA_OVERLAY_MS = 60_000L
        const val ACTION_DUA_OFF = "com.abobakerahmed.rafiq.DUA_OFF"

        private const val WAKE_TIMEOUT_MS = 60 * 60 * 1000L

        fun start(context: Context, prayer: Prayer, atText: String, soundId: String) {
            val intent = Intent(context, AdhanService::class.java).apply {
                action = ACTION_PLAY
                putExtra(EXTRA_PRAYER, prayer.name)
                putExtra(EXTRA_AT_TEXT, atText)
                putExtra(EXTRA_SOUND, soundId)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        /** The volume key's stop: nothing is left behind, so the notification goes at once. */
        fun stopNow(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, AdhanService::class.java).apply {
                        action = ACTION_STOP
                        putExtra(EXTRA_NOW, true)
                    }
                )
            }
        }

        const val EXTRA_NOW = "now"

        fun stop(context: Context) {
            runCatching {
                context.startService(Intent(context, AdhanService::class.java).apply { action = ACTION_STOP })
            }
        }
    }

    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var focusRequest: Any? = null
    private var playingPrayer: String? = null

    // The adhan plays on whichever alert type the user chose, so ringtone, alarm, media and
    // notification really are different: they route to a different stream and behave differently
    // when the phone is silenced.
    private val audioAttributes: AudioAttributes
        get() = com.abobakerahmed.rafiq.core.Notifications.attributesOf(this)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_MUTE) {
            runCatching { player?.setVolume(0f, 0f) }
            return START_STICKY
        }
        if (intent?.action == ACTION_STOP) {
            stopPlayback(now = intent.getBooleanExtra(EXTRA_NOW, false))
            return START_NOT_STICKY
        }
        val prefs = Prefs(this)
        val prayer = Prayer.entries.firstOrNull { it.name == intent?.getStringExtra(EXTRA_PRAYER) } ?: Prayer.FAJR
        val atText = intent?.getStringExtra(EXTRA_AT_TEXT).orEmpty()
        val soundId = intent?.getStringExtra(EXTRA_SOUND)
            ?: if (prayer == Prayer.FAJR) prefs.soundFajr else prefs.soundOther

        if (playingPrayer == prayer.name && player?.isPlaying == true) return START_NOT_STICKY

        val notification = Notifications.adhanServiceNotification(this, prayer, atText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(Notifications.ID_ADHAN, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(Notifications.ID_ADHAN, notification)
        }

        queueFollowUps()
        play(soundId, prayer)
        return START_NOT_STICKY
    }

    /**
     * Sounds queued to follow the adhan: the dua, when its switch is on. The salawat is no longer
     * tied to the adhan; it runs on its own times through the day.
     */
    private val followUps = ArrayDeque<String>()


    private fun queueFollowUps() {
        followUps.clear()
        val p = com.abobakerahmed.rafiq.core.Prefs(this)
        if (p.duaAfterAdhan && SoundStore.exists(this, p.soundDua)) followUps.addLast(p.soundDua)
    }

    /** Tells the adhan screen that the dua has started, or that it has ended. */
    private fun announceDua(on: Boolean) {
        runCatching {
            sendBroadcast(Intent(if (on) ACTION_DUA_ON else ACTION_DUA_OFF).setPackage(packageName))
        }
    }

    private fun play(soundId: String, prayer: Prayer) {
        stopPlayerOnly()
        // The dua after the adhan has its own screen; it appears when its sound starts and goes
        // when the sound ends or is stopped.
        announceDua(soundId == Prefs(this).soundDua)
        playingPrayer = prayer.name
        val safe = SoundStore.safeId(this, soundId)
        val uri = SoundStore.uri(this, safe) ?: run {
            stopPlayback()
            return
        }
        requestFocus()
        holdWakeLock()

        val mp = MediaPlayer()
        player = mp
        setPlaying(true)
        setStream(audioAttributes.volumeControlStream)
        AlertSession.start(this)
        mp.setAudioAttributes(audioAttributes)
        // The chosen type's own level, over its own channel's maximum, while the sound plays with
        // the alarm's behaviour.
        val level = com.abobakerahmed.rafiq.core.Notifications.levelOf(this)
        runCatching { mp.setVolume(level, level) }
        runCatching { mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK) }
        mp.setOnCompletionListener {
            val next = followUps.removeFirstOrNull()
            when {
                next != null -> play(next, prayer)
                // The adhan is over: the dua takes the full screen for a minute, whether or not a
                // dua sound is set. Nothing is left holding the phone awake while it is up.
                Prefs(this).duaAfterAdhan -> {
                    releaseWakeLock()
                    announceDua(true)
                    stopHandler.removeCallbacksAndMessages(null)
                    // The silence begins when the dua is over, not when the adhan began.
                    stopHandler.postDelayed({ silentAfterAdhan(); stopPlayback() }, DUA_OVERLAY_MS)
                }
                else -> {
                    silentAfterAdhan()
                    stopPlayback()
                }
            }
        }
        mp.setOnErrorListener { _, _, _ ->
            if (safe != SoundStore.BUNDLED_RAFIQ) play(SoundStore.BUNDLED_RAFIQ, prayer) else stopPlayback()
            true
        }
        runCatching {
            mp.setDataSource(this, uri)
            mp.prepare()
            mp.start()
        }.onFailure {
            if (safe != SoundStore.BUNDLED_RAFIQ) play(SoundStore.BUNDLED_RAFIQ, prayer) else stopPlayback()
        }
    }

    private fun requestFocus() {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(audioAttributes)
                    .setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener { }
                    .build()
                am.requestAudioFocus(request)
                focusRequest = request
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    com.abobakerahmed.rafiq.core.Notifications.streamOf(com.abobakerahmed.rafiq.core.Prefs(this).alertStream),
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
        }
    }

    private fun abandonFocus() {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            val request = focusRequest
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && request is AudioFocusRequest) {
                am.abandonAudioFocusRequest(request)
            } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
            focusRequest = null
        }
    }

    private val stopHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun releaseWakeLock() {
        wakeLock?.let { runCatching { if (it.isHeld) it.release() } }
        wakeLock = null
    }

    private fun holdWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rafiq:adhan").apply {
            setReferenceCounted(false)
            acquire(WAKE_TIMEOUT_MS)
        }
    }

    private fun stopPlayerOnly() {
        runCatching { player?.setOnCompletionListener(null) }
        runCatching { player?.setOnErrorListener(null) }
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        setPlaying(false)
        AlertSession.stopIfSilent()
    }

    /**
     * Silent at prayer begins here, when the adhan has finished playing (and the dua after it,
     * when it is on), and never at the prayer's own minute: silencing the phone first is what made
     * the adhan itself arrive with no sound. The end of the silence is placed at the same moment,
     * so the phone can never be left silent with nothing to bring it back.
     */
    private fun silentAfterAdhan() {
        val prefs = Prefs(this)
        // The prayer this service is playing for, recorded when playback started.
        val key = (playingPrayer ?: return).lowercase()
        if (!com.abobakerahmed.rafiq.core.SilentAtPrayer.applies(prefs, key)) return
        if (com.abobakerahmed.rafiq.core.SilentAtPrayer.engage(this, prefs)) {
            com.abobakerahmed.rafiq.core.SilentAtPrayer.armEnd(
                this, com.abobakerahmed.rafiq.core.SilentAtPrayer.minutesFor(prefs, key)
            )
        }
    }

    private fun stopPlayback(now: Boolean = false) {
        announceDua(false)
        stopPlayerOnly()
        abandonFocus()
        wakeLock?.let { runCatching { if (it.isHeld) it.release() } }
        wakeLock = null
        playingPrayer = null
        // The adhan's notification goes when the adhan ends, not when he swipes it: at once, or
        // after the delay he set. Detaching keeps it alive for that delay instead of orphaning it.
        // A stop he pressed leaves nothing behind; the delay he configured is for a sound that
        // finished on its own.
        val after = if (now) 0 else com.abobakerahmed.rafiq.core.Prefs(this).notifAfterMinutes
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(if (after > 0) STOP_FOREGROUND_DETACH else STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(after <= 0)
        }
        if (after > 0) {
            com.abobakerahmed.rafiq.core.NotifCancel.schedule(this, com.abobakerahmed.rafiq.core.Notifications.ID_ADHAN, after)
        } else {
            com.abobakerahmed.rafiq.core.NotifCancel.cancelNow(this, com.abobakerahmed.rafiq.core.Notifications.ID_ADHAN)
        }
        // The adhan is over, so its full screen goes with it: it was the adhan's screen, not a page
        // he has to close himself. The dua's own screen closes the same way when its sound ends.
        com.abobakerahmed.rafiq.core.SoundScreens.close(this)
        stopSelf()
    }

    override fun onDestroy() {
        stopPlayerOnly()
        abandonFocus()
        wakeLock?.let { runCatching { if (it.isHeld) it.release() } }
        wakeLock = null
        super.onDestroy()
    }
}
