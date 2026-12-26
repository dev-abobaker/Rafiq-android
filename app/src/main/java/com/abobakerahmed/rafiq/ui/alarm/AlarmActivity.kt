package com.abobakerahmed.rafiq.ui.alarm

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.ReminderScheduler
import com.abobakerahmed.rafiq.core.Reminders
import com.abobakerahmed.rafiq.core.SoundStore
import com.abobakerahmed.rafiq.core.TimeFmt

/**
 * The ringing reminder: pure black over the lock screen, the reminder's name and time, stop, and a
 * snooze for the minutes the user set on that reminder. A volume key does what he chose for it.
 */
class AlarmActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_ID = "reminder_id"
        private const val EXTRA_LABEL = "label"
        private const val EXTRA_TIME = "time"
        private const val EXTRA_TONE = "tone"
        private const val EXTRA_SNOOZE = "snooze"
        private const val EXTRA_VOLUME = "volume"

        fun intent(
            context: Context,
            id: Long,
            label: String,
            time: String,
            tone: String,
            snooze: Int,
            volume: Int,
            preview: Boolean = false
        ): Intent = Intent(context, AlarmActivity::class.java).apply {
            putExtra(com.abobakerahmed.rafiq.core.Preview.EXTRA, preview)
            putExtra(EXTRA_ID, id)
            putExtra(EXTRA_LABEL, label)
            putExtra(EXTRA_TIME, time)
            putExtra(EXTRA_TONE, tone)
            putExtra(EXTRA_SNOOZE, snooze)
            putExtra(EXTRA_VOLUME, volume)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
    }

    private var player: MediaPlayer? = null
    private var focusRequest: android.media.AudioFocusRequest? = null

    /** True when this screen was opened as a preview from the settings, so stop can close it. */
    private var isPreview = false

    private val previewReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            if (intent?.action == com.abobakerahmed.rafiq.core.Preview.ACTION_STOP && isPreview) finish()
        }
    }
    private var reminderId = -1L
    private var snoozeMinutes = 10
    private var volumeAction = Reminders.VOLUME_NOTHING
    private var muted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(com.abobakerahmed.rafiq.core.ScreenStyle.theme(this, com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ALARM))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_alarm)
        isPreview = intent.getBooleanExtra(com.abobakerahmed.rafiq.core.Preview.EXTRA, false)
        // «تفعيل الشاشة الكاملة» off: the alarm still rings, it just does not take the screen. The
        // preview is his own press in settings, so it always shows.
        if (!isPreview && !com.abobakerahmed.rafiq.core.Prefs(this).screenBool(
                com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ALARM,
                com.abobakerahmed.rafiq.core.ScreenStyle.KEY_ENABLED,
                true
            )
        ) {
            finish()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        reminderId = intent.getLongExtra(EXTRA_ID, -1L)
        snoozeMinutes = intent.getIntExtra(EXTRA_SNOOZE, 10).coerceIn(1, 60)
        // A reminder may carry its own choice; anything else follows the one global setting.
        volumeAction = intent.getIntExtra(EXTRA_VOLUME, -1).takeIf { it >= 0 }
            ?: com.abobakerahmed.rafiq.core.Prefs(this).volumeAction

        findViewById<TextView>(R.id.alarm_name).text =
            intent.getStringExtra(EXTRA_LABEL) ?: getString(R.string.reminder_default_label)
        findViewById<TextView>(R.id.alarm_time).text =
            intent.getStringExtra(EXTRA_TIME) ?: TimeFmt.clock(java.util.Calendar.getInstance())
        findViewById<TextView>(R.id.alarm_snooze).text =
            getString(R.string.alarm_snooze, TimeFmt.digits(snoozeMinutes.toString()))

        findViewById<android.view.View>(R.id.alarm_stop).setOnClickListener { stopAlarm() }
        findViewById<android.view.View>(R.id.alarm_snooze).setOnClickListener { snooze() }

        val stopButton = findViewById<com.google.android.material.button.MaterialButton>(R.id.alarm_stop)
        val snoozeButton = findViewById<com.google.android.material.button.MaterialButton>(R.id.alarm_snooze)
        stopButton.tag = "primary"
        com.abobakerahmed.rafiq.core.ScreenStyle.decorate(
            this,
            com.abobakerahmed.rafiq.core.ScreenStyle.Targets(
                findViewById(R.id.alarm_root),
                findViewById(R.id.alarm_scrim),
                findViewById(R.id.alarm_column),
                findViewById(R.id.alarm_panel),
                findViewById(R.id.alarm_name),
                findViewById(R.id.alarm_time),
                null,
                listOf(stopButton, snoozeButton)
            ),
            com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ALARM
        )

        startTone(intent.getStringExtra(EXTRA_TONE) ?: "")
    }

    private fun startTone(toneId: String) {
        val uri = SoundStore.uri(this, SoundStore.safeId(this, toneId.ifBlank { SoundStore.BUNDLED_RAFIQ }))
            ?: return
        // One sound at a time: the alert stops the app's own preview player, and asks the phone for
        // the sound so anything else playing pauses instead of running over the adhan.
        com.abobakerahmed.rafiq.core.PreviewAudio.stop()
        takeAudioFocus()
        // While this rings, the app's own alerts stay silent.
        com.abobakerahmed.rafiq.core.AdhanPlaying.on = true
        player = runCatching {
            MediaPlayer().apply {
                // The reminder tone plays on the alert type the user chose.
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(
                            com.abobakerahmed.rafiq.core.Notifications.usageOf(
                                com.abobakerahmed.rafiq.core.Prefs(this@AlarmActivity).alertStream
                            )
                        )
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmActivity, uri)
                isLooping = true
                prepare()
                start()
            }
        }.getOrNull()
        // The shared volume handler can now reach this ringing screen: silence it, or postpone it by
        // the minutes this alarm or occasion was set with.
        com.abobakerahmed.rafiq.core.AlarmNow.stream =
            com.abobakerahmed.rafiq.core.Notifications.attributesOf(this).volumeControlStream
        com.abobakerahmed.rafiq.core.AlarmNow.silence = { runCatching { stopAlarm() } }
        com.abobakerahmed.rafiq.core.AlarmNow.postpone = { runCatching { snooze() } }
        com.abobakerahmed.rafiq.core.AlarmNow.mute = { runCatching { mute() } }
        com.abobakerahmed.rafiq.core.AlarmNow.playing = true
        // The alarm screen's own player joins the shared session like every other sound, so the
        // volume key reaches it the same way whether the screen has focus or not.
        com.abobakerahmed.rafiq.core.AlertSession.start(this)
    }

    private fun mute() {
        muted = true
        runCatching { player?.pause() }
    }

    private fun snooze() {
        if (reminderId > 0) ReminderScheduler.snooze(this, reminderId, snoozeMinutes)
        finishAlarm()
    }

    private fun stopAlarm() = finishAlarm()

    private fun takeAudioFocus() {
        runCatching {
            val am = getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
            if (focusRequest == null) {
                focusRequest = android.media.AudioFocusRequest.Builder(
                    android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                ).setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                ).build()
            }
            am.requestAudioFocus(focusRequest!!)
        }
    }

    private fun dropAudioFocus() {
        runCatching {
            val am = getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
        }
        focusRequest = null
    }

    private fun finishAlarm() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        dropAudioFocus()
        com.abobakerahmed.rafiq.core.AdhanPlaying.on = false
        com.abobakerahmed.rafiq.core.AlarmNow.clear()
        clearNotification()
        finish()
    }

    /**
     * The ringing alarm's notification is taken away here, by the app: at once, or after the delay
     * he set for how long a notification should outlast its alert.
     */
    private fun clearNotification() {
        if (isPreview) return
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        if (id < 0) return
        val notifId = com.abobakerahmed.rafiq.core.Notifications.ID_REMINDER + (id % 100).toInt()
        val after = com.abobakerahmed.rafiq.core.Prefs(this).notifAfterMinutes
        if (after > 0) {
            com.abobakerahmed.rafiq.core.NotifCancel.schedule(this, notifId, after)
        } else {
            com.abobakerahmed.rafiq.core.NotifCancel.cancelNow(this, notifId)
        }
    }

    /** A volume key does the action the user chose for this reminder. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return super.onKeyDown(keyCode, event)
        }
        when (volumeAction) {
            Reminders.VOLUME_MUTE -> if (!muted) mute()
            Reminders.VOLUME_SNOOZE -> snooze()
            Reminders.VOLUME_STOP -> stopAlarm()
            // Up on one key and down on the other, on the stream the alarm itself plays on, so the
            // keys behave the way they do for any other alarm on the phone.
            Reminders.VOLUME_LEVEL -> {
                val up = keyCode == KeyEvent.KEYCODE_VOLUME_UP
                stepVolume(if (up) 1 else -1)
            }
            else -> Unit
        }
        return true
    }

    /** Moves the alarm's own volume one step and says where it landed. */
    private fun stepVolume(direction: Int) {
        runCatching {
            val audio = getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
            val stream = android.media.AudioManager.STREAM_ALARM
            val max: Int = audio.getStreamMaxVolume(stream)
            val next: Int = (audio.getStreamVolume(stream) + direction).coerceIn(0, max)
            audio.setStreamVolume(stream, next, 0)
            android.widget.Toast.makeText(
                this, getString(R.string.volume_level_now, next, max), android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onStart() {
        super.onStart()
        androidx.core.content.ContextCompat.registerReceiver(
            this, previewReceiver,
            android.content.IntentFilter(com.abobakerahmed.rafiq.core.Preview.ACTION_STOP),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStop() {
        runCatching { unregisterReceiver(previewReceiver) }
        super.onStop()
    }

    override fun onDestroy() {
        com.abobakerahmed.rafiq.core.AlarmNow.clear()
        runCatching { player?.release() }
        player = null
        clearNotification()
        // A preview screen owns its sound: leaving it, by the stop button, back or a dismissal,
        // tells the settings screen to stop anything it was playing as well.
        if (isPreview) com.abobakerahmed.rafiq.core.PreviewAudio.stop()
        if (isPreview) com.abobakerahmed.rafiq.core.Preview.markEnded()
        if (isPreview) runCatching {
            sendBroadcast(
                android.content.Intent(com.abobakerahmed.rafiq.core.Preview.ACTION_STOPPED)
                    .setPackage(packageName)
            )
        }
        super.onDestroy()
    }
}
