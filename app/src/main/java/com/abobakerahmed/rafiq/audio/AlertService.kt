package com.abobakerahmed.rafiq.audio

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.abobakerahmed.rafiq.core.AlertSession
import com.abobakerahmed.rafiq.core.Notifications
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.SoundStore

/**
 * Plays one alert clip to its end, outside the notification.
 *
 * A notification's own sound belongs to the shade: Android stops it the moment the shade is pulled
 * down, and on some phones the heads-up is cancelled outright, which took the sound with it. So the
 * app plays the clip itself, in a foreground service with audio focus and a wake lock, and the
 * notification it posts is silent. Opening or closing the shade then changes nothing at all: the
 * clip is never restarted, never cut, and always runs to the end.
 */
class AlertService : Service() {

    companion object {
        const val ACTION_ALERT = "com.abobakerahmed.rafiq.ALERT"
        const val ACTION_STOP = "com.abobakerahmed.rafiq.ALERT_STOP"

        /** True while this service is making a sound: the volume keys ask this before acting. */
        @Volatile
        var playing: Boolean = false
            private set

        fun setPlaying(value: Boolean) { playing = value }

        /** The stream this alert is actually on, for «مستوى الصوت». */
        @Volatile
        var playingStream: Int = android.media.AudioManager.STREAM_ALARM
            private set

        fun setStream(value: Int) { playingStream = value }

        const val ACTION_MUTE = "com.abobakerahmed.rafiq.ALERT_MUTE"
        const val EXTRA_SOUND = "alert_sound"
        const val EXTRA_NOTIF_ID = "alert_notif_id"
        const val EXTRA_LINE = "alert_line"
        const val EXTRA_CHANNEL = "alert_channel"
        private const val WAKE_TIMEOUT_MS = 15 * 60 * 1000L

        fun start(
            context: Context,
            soundId: String,
            notifId: Int,
            line: String,
            channel: String
        ) {
            val intent = Intent(context, AlertService::class.java).apply {
                action = ACTION_ALERT
                putExtra(EXTRA_SOUND, soundId)
                putExtra(EXTRA_NOTIF_ID, notifId)
                putExtra(EXTRA_LINE, line)
                putExtra(EXTRA_CHANNEL, channel)
            }
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
        }
    }

    private var player: MediaPlayer? = null
    private var notifId: Int = Notifications.ID_SALAWAT
    private var wakeLock: PowerManager.WakeLock? = null
    private var focus: Any? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_MUTE) {
            runCatching { player?.setVolume(0f, 0f) }
            return START_STICKY
        }
        if (intent?.action == ACTION_STOP) {
            stopPlayback()
            return START_NOT_STICKY
        }
        val soundId = intent?.getStringExtra(EXTRA_SOUND) ?: return START_NOT_STICKY
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, Notifications.ID_SALAWAT)
        this.notifId = notifId
        val line = intent.getStringExtra(EXTRA_LINE).orEmpty()
        val channel = intent.getStringExtra(EXTRA_CHANNEL) ?: Notifications.CH_SALAWAT

        val notification = Notifications.alertNotification(this, notifId, channel, line)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(notifId, notification)
        }
        play(soundId)
        return START_NOT_STICKY
    }

    private fun play(soundId: String) {
        stopPlayerOnly()
        val uri = SoundStore.uri(this, SoundStore.safeId(this, soundId)) ?: run {
            stopPlayback()
            return
        }
        requestFocus()
        holdWakeLock()
        val mp = MediaPlayer()
        player = mp
        setPlaying(true)
        setStream(Notifications.attributesOf(this).volumeControlStream)
        AlertSession.start(this)
        mp.setAudioAttributes(Notifications.attributesOf(this))
        // The chosen type's own level over its own channel's maximum.
        val level = Notifications.levelOf(this)
        runCatching { mp.setVolume(level, level) }
        runCatching { mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK) }
        mp.setOnCompletionListener { stopPlayback() }
        mp.setOnErrorListener { _, _, _ ->
            val fallback = SoundStore.BUNDLED_RAFIQ
            if (SoundStore.safeId(this, soundId) != fallback) play(fallback) else stopPlayback()
            true
        }
        runCatching {
            mp.setDataSource(this, uri)
            mp.prepare()
            mp.start()
        }.onFailure { stopPlayback() }
    }

    private fun requestFocus() {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val attributes = Notifications.attributesOf(this)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(attributes)
                    .setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener { }
                    .build()
                am.requestAudioFocus(request)
                focus = request
            }
        }
    }

    private fun abandonFocus() {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            val request = focus
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && request is AudioFocusRequest) {
                am.abandonAudioFocusRequest(request)
            }
            focus = null
        }
    }

    private fun holdWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rafiq:alert").apply {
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

    private fun stopPlayback() {
        stopPlayerOnly()
        abandonFocus()
        wakeLock?.let { runCatching { if (it.isHeld) it.release() } }
        wakeLock = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
        else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        // The player stopping is not the whole finish: the notification goes too, so nothing of the
        // alert is left sitting in his shade.
        runCatching {
            (getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).cancel(notifId)
        }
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
