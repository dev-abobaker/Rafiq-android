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
        volumeAction = intent.getIntExtra(EXTRA_VOLUME, Reminders.VOLUME_NOTHING)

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

    private fun finishAlarm() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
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
            else -> Unit
        }
        return true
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
        runCatching { player?.release() }
        player = null
        clearNotification()
        // A preview screen owns its sound: leaving it, by the stop button, back or a dismissal,
        // tells the settings screen to stop anything it was playing as well.
        if (isPreview) com.abobakerahmed.rafiq.core.PreviewAudio.stop()
        if (isPreview) runCatching {
            sendBroadcast(
                android.content.Intent(com.abobakerahmed.rafiq.core.Preview.ACTION_STOPPED)
                    .setPackage(packageName)
            )
        }
        super.onDestroy()
    }
}
