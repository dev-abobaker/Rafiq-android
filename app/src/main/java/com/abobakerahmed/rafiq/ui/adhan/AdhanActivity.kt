package com.abobakerahmed.rafiq.ui.adhan

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.audio.AdhanService
import com.abobakerahmed.rafiq.core.Prayer
import com.abobakerahmed.rafiq.core.TimeFmt
import java.util.Calendar

/** The full-screen adhan: pure black, the prayer, its time, and two buttons. */
class AdhanActivity : AppCompatActivity() {

    private var duaOverlay: android.view.View? = null
    private val duaReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            when (intent?.action) {
                AdhanService.ACTION_DUA_ON -> showDua(true)
                AdhanService.ACTION_DUA_OFF -> showDua(false)
                com.abobakerahmed.rafiq.core.Preview.ACTION_STOP -> if (isPreview) finish()
                com.abobakerahmed.rafiq.core.SoundScreens.ACTION_CLOSE -> finish()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = android.content.IntentFilter().apply {
            addAction(AdhanService.ACTION_DUA_ON)
            addAction(AdhanService.ACTION_DUA_OFF)
            addAction(com.abobakerahmed.rafiq.core.Preview.ACTION_STOP)
            addAction(com.abobakerahmed.rafiq.core.SoundScreens.ACTION_CLOSE)
        }
        androidx.core.content.ContextCompat.registerReceiver(
            this, duaReceiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStop() {
        runCatching { unregisterReceiver(duaReceiver) }
        super.onStop()
    }

    /**
     * The dua after the adhan, full screen over the adhan screen: its text, a stop button that
     * ends it, and a hide button that closes it without stopping the sound.
     */
    /**
     * The dua takes the screen alone: while it is up the adhan's own text and buttons are hidden,
     * so the two sets never show through each other.
     */
    private fun showDua(visible: Boolean) {
        duaOverlay?.visibility = if (visible) android.view.View.VISIBLE else android.view.View.GONE
        findViewById<android.view.View?>(R.id.adhan_column)?.visibility =
            if (visible) android.view.View.INVISIBLE else android.view.View.VISIBLE
    }

    /** True when this screen was opened as a preview from the settings, so stop can close it. */
    private var isPreview = false

    /**
     * The tone a preview plays. It belongs to this screen, exactly as the alarm screen's preview
     * tone belongs to that one: it starts when the screen opens and it ends when the screen ends,
     * whichever way it is left.
     */
    private var previewPlayer: android.media.MediaPlayer? = null

    /** The preview's loudness, moved by «مستوى الصوت» on this screen alone. */
    private var previewLevel = 1f

    private fun startPreviewTone() {
        val prefs = com.abobakerahmed.rafiq.core.Prefs(this)
        val id = com.abobakerahmed.rafiq.core.SoundStore.safeId(this, prefs.soundOther)
        val uri = com.abobakerahmed.rafiq.core.SoundStore.uri(this, id) ?: return
        com.abobakerahmed.rafiq.core.PreviewAudio.stop()
        previewPlayer = runCatching {
            android.media.MediaPlayer().apply {
                setAudioAttributes(com.abobakerahmed.rafiq.core.Notifications.attributesOf(this@AdhanActivity))
                setDataSource(this@AdhanActivity, uri)
                prepare()
                start()
            }
        }.getOrNull()
        // The preview's player is the app's own, so it is handed to the shared layer: the volume
        // keys then carry out the chosen action here exactly as they do for a real alert.
        if (previewPlayer != null) {
            com.abobakerahmed.rafiq.core.PreviewAudio.adopt(this) { stopPreviewTone() }
            com.abobakerahmed.rafiq.core.PreviewAudio.playingStreamOf(
                com.abobakerahmed.rafiq.core.Notifications.attributesOf(this).volumeControlStream
            )
            // The preview answers the key with its own sound: the shared layer had no preview
            // action here, so «مستوى الصوت» stepped the phone's stream and the preview itself never
            // changed — which on the phone reads as the keys doing nothing at all.
            com.abobakerahmed.rafiq.core.PreviewAudio.onVolumeKey = { action, up ->
                when (action) {
                    com.abobakerahmed.rafiq.core.Reminders.VOLUME_STOP,
                    com.abobakerahmed.rafiq.core.Reminders.VOLUME_SNOOZE -> stopPreviewTone()
                    com.abobakerahmed.rafiq.core.Reminders.VOLUME_LEVEL -> {
                        previewLevel = (previewLevel + if (up) 0.15f else -0.15f).coerceIn(0f, 1f)
                        runCatching { previewPlayer?.setVolume(previewLevel, previewLevel) }
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun stopPreviewTone() {
        // The preview's own answer goes with its sound, so a later screen's keys are not run
        // through a handler for a preview that has ended.
        com.abobakerahmed.rafiq.core.PreviewAudio.onVolumeKey = null
        // The layer is told the preview is over too: left adopted, it still reported a sound in
        // progress, and a later key press anywhere was taken for a preview's and swallowed.
        com.abobakerahmed.rafiq.core.PreviewAudio.releaseAdopted()
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
    }

    /**
     * A preview owns its sound: when the screen goes, the sound goes with it, whichever way it was
     * left (the stop button, back, or a dismissal). The adhan service is stopped here too, and the
     * settings screen is told to stop anything it was playing itself.
     */
    override fun onDestroy() {
        if (isPreview) {
            stopPreviewTone()
            runCatching { AdhanService.stop(this) }
            com.abobakerahmed.rafiq.core.PreviewAudio.stop()
            com.abobakerahmed.rafiq.core.Preview.markEnded()
            runCatching {
                sendBroadcast(
                    Intent(com.abobakerahmed.rafiq.core.Preview.ACTION_STOPPED)
                        .setPackage(packageName)
                )
            }
        }
        super.onDestroy()
    }

    /** True when the preview opens straight onto the dua, from its own card in the settings. */
    private var isDuaPreview = false

    private fun duaOverlayView(): android.view.View {
        val ctx = this
        // The dua's own look, from its own card: background, how much shows through, and the ink
        // that reads on it.
        val style = com.abobakerahmed.rafiq.core.ScreenStyle
        val prefs = com.abobakerahmed.rafiq.core.Prefs(this)
        val clear = prefs.screenBool(style.SCOPE_DUA, style.KEY_CLEAR, false)
        val opacity = prefs.screenInt(style.SCOPE_DUA, style.KEY_OPACITY, 20).coerceIn(0, 100)
        val bg = when (prefs.screenInt(style.SCOPE_DUA, style.KEY_BACKGROUND, style.BG_BLACK)) {
            style.BG_WHITE -> android.graphics.Color.WHITE
            style.BG_COLOR -> prefs.screenInt(style.SCOPE_DUA, style.KEY_COLOR, 0xFF101010.toInt())
            else -> android.graphics.Color.BLACK
        }
        val alpha = if (clear) (100 - opacity) * 255 / 100 else 255
        val luma = (0.2126f * android.graphics.Color.red(bg) +
            0.7152f * android.graphics.Color.green(bg) +
            0.0722f * android.graphics.Color.blue(bg)) / 255f
        val ink = if (luma > 0.62f) 0xFF1B1B1B.toInt() else 0xFFFFF6E8.toInt()
        val accent = style.accentOf(this, prefs.screenInt(style.SCOPE_DUA, style.KEY_ACCENT, 0))
        val box = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setBackgroundColor((bg and 0x00FFFFFF) or (alpha shl 24))
            setPadding(48, 48, 48, 48)
            visibility = android.view.View.GONE
            isClickable = true
        }
        box.addView(android.widget.TextView(ctx).apply {
            setText(R.string.dua_after_adhan)
            textSize = 20f
            setTextColor(accent)
            gravity = android.view.Gravity.CENTER
        })
        box.addView(android.widget.TextView(ctx).apply {
            setText(R.string.dua_after_adhan_text)
            textSize = 17f
            setTextColor(ink)
            gravity = android.view.Gravity.CENTER
            setPadding(0, 32, 0, 40)
        })
        val buttons = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
        }
        buttons.addView(com.google.android.material.button.MaterialButton(ctx).apply {
            setText(R.string.dua_stop)
            isAllCaps = false
            textSize = 14f
            setTextColor(com.abobakerahmed.rafiq.ui.Ui.onAccent(ctx))
            strokeWidth = 0
            backgroundTintList = android.content.res.ColorStateList.valueOf(com.abobakerahmed.rafiq.ui.Ui.primary(ctx))
            val pad = com.abobakerahmed.rafiq.ui.Ui.dp(ctx, 12f)
            setPadding(pad, pad, pad, pad)
            layoutParams = android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginEnd = com.abobakerahmed.rafiq.ui.Ui.dp(ctx, 8f) }
            setOnClickListener {
                AdhanService.stop(ctx)
                showDua(false)
                finish()
            }
        })
        buttons.addView(com.google.android.material.button.MaterialButton(ctx).apply {
            setText(R.string.dua_hide)
            isAllCaps = false
            textSize = 14f
            setTextColor(com.abobakerahmed.rafiq.ui.Ui.onAccent(ctx))
            strokeWidth = 0
            backgroundTintList = android.content.res.ColorStateList.valueOf(com.abobakerahmed.rafiq.ui.Ui.primary(ctx))
            val pad = com.abobakerahmed.rafiq.ui.Ui.dp(ctx, 12f)
            setPadding(pad, pad, pad, pad)
            layoutParams = android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { showDua(false) }
        })
        box.addView(buttons)
        return box
    }

    companion object {
        private const val EXTRA_PRAYER = "prayer"
        private const val EXTRA_AT = "at"
        private const val EXTRA_DUA = "dua"

        fun intent(
            context: Context,
            prayerName: String,
            atText: String,
            preview: Boolean = false,
            dua: Boolean = false
        ): Intent =
            Intent(context, AdhanActivity::class.java).apply {
                putExtra(EXTRA_PRAYER, prayerName)
                putExtra(EXTRA_AT, atText)
                putExtra(com.abobakerahmed.rafiq.core.Preview.EXTRA, preview)
                putExtra(EXTRA_DUA, dua)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(com.abobakerahmed.rafiq.core.ScreenStyle.theme(this, com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN))
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_adhan)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        isPreview = intent.getBooleanExtra(com.abobakerahmed.rafiq.core.Preview.EXTRA, false)

        // «تفعيل الشاشة الكاملة» off: the adhan still rings, the screen stays as it was.

        if (!isPreview && !com.abobakerahmed.rafiq.core.Prefs(this).screenBool(

                com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN,

                com.abobakerahmed.rafiq.core.ScreenStyle.KEY_ENABLED,

                true

            )

        ) {

            finish()

            return

        }
        isDuaPreview = intent.getBooleanExtra(EXTRA_DUA, false)
        // A preview of the adhan screen rings its own tone from here, so the sound and the screen
        // start and stop together and the settings page never holds one of its own.
        if (isPreview && !isDuaPreview) startPreviewTone()
        val prayerName = intent.getStringExtra(EXTRA_PRAYER) ?: Prayer.FAJR.name
        val prayer = Prayer.entries.firstOrNull { it.name == prayerName } ?: Prayer.FAJR
        val atText = intent.getStringExtra(EXTRA_AT) ?: TimeFmt.clock(Calendar.getInstance())

        findViewById<TextView>(R.id.adhan_prayer).setText(com.abobakerahmed.rafiq.core.Prayer.displayLabel(this, prayer))
        findViewById<TextView>(R.id.adhan_time).text = atText

        findViewById<android.view.View>(R.id.btn_stop).setOnClickListener {
            AdhanService.stop(this)
            finish()
        }
        findViewById<android.view.View>(R.id.btn_hide).setOnClickListener { finish() }

        duaOverlay = duaOverlayView()
        (findViewById<android.view.ViewGroup>(android.R.id.content)).addView(
            duaOverlay,
            android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        duaOverlay?.visibility = android.view.View.GONE

        // The user's own look for this screen: background, opacity, face, colour, layout, buttons.
        val stop = findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_stop)
        val hide = findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_hide)
        stop.tag = "primary"
        com.abobakerahmed.rafiq.core.ScreenStyle.decorate(
            this,
            com.abobakerahmed.rafiq.core.ScreenStyle.Targets(
                findViewById(R.id.adhan_root),
                findViewById(R.id.adhan_scrim),
                findViewById(R.id.adhan_column),
                findViewById(R.id.adhan_panel),
                findViewById(R.id.adhan_prayer),
                findViewById(R.id.adhan_time),
                findViewById(R.id.adhan_label),
                listOf(stop, hide)
            ),
            if (isDuaPreview) com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_DUA
            else com.abobakerahmed.rafiq.core.ScreenStyle.SCOPE_ADHAN
        )
    }

    /**
     * The volume keys on this screen too. The full-screen adhan and the duʿa after it sit on top of
     * everything else, so without this the key reached no handler of ours at all and a press did
     * nothing while the sound played.
     */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (com.abobakerahmed.rafiq.core.VolumeActions.handle(this, keyCode)) return true
        return super.onKeyDown(keyCode, event)
    }
}
