package com.abobakerahmed.rafiq.ui.adhan

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Notifications
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

/**
 * The dua after the adhan, on its own screen: the words written out, the recording playing, and the
 * screen closing itself when the recording ends. Two controls: stop, which ends the sound and the
 * screen, and hide, which takes the screen away and lets the sound finish.
 */
class DuaAfterAdhanActivity : AppCompatActivity() {

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, DuaAfterAdhanActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    private var player: MediaPlayer? = null

    /** The volume keys reach this screen through the shared handler, which finds it here. */
    private val closeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            if (intent?.action == com.abobakerahmed.rafiq.core.SoundScreens.ACTION_CLOSE) finish()
        }
    }
    private lateinit var prefs: Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        com.abobakerahmed.rafiq.core.ThemeManager.applyTheme(this)
        setContentView(build())
        androidx.core.content.ContextCompat.registerReceiver(
            this, closeReceiver,
            android.content.IntentFilter(com.abobakerahmed.rafiq.core.SoundScreens.ACTION_CLOSE),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        start()
        publish()
    }

    private fun build(): android.view.View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.color(this@DuaAfterAdhanActivity, android.R.attr.colorBackground))
            setPadding(Ui.dp(this@DuaAfterAdhanActivity, 12f), Ui.dp(this@DuaAfterAdhanActivity, 10f),
                Ui.dp(this@DuaAfterAdhanActivity, 12f), Ui.dp(this@DuaAfterAdhanActivity, 12f))
        }

        // The shared header band, the same coordinates as every other page.
        root.addView(com.abobakerahmed.rafiq.ui.Headers.build(
            this, R.string.dua_after_adhan, R.drawable.ic_beads
        ))

        val words = card()
        content(words).addView(TextView(this).apply {
            setText(R.string.dua_after_adhan_text)
            textSize = 19f
            // The app's font, not a pinned one: this screen has no font setting of its own.
            typeface = com.abobakerahmed.rafiq.ui.Fonts.appFace(
                this@DuaAfterAdhanActivity,
                com.abobakerahmed.rafiq.core.Prefs(this@DuaAfterAdhanActivity).appFont
            )
            setTextColor(Ui.onSurface(this@DuaAfterAdhanActivity))
            setLineSpacing(Ui.dp(this@DuaAfterAdhanActivity, 8f).toFloat(), 1f)
            gravity = Gravity.CENTER
            setPadding(Ui.dp(this@DuaAfterAdhanActivity, 8f), Ui.dp(this@DuaAfterAdhanActivity, 14f),
                Ui.dp(this@DuaAfterAdhanActivity, 8f), Ui.dp(this@DuaAfterAdhanActivity, 14f))
        })
        root.addView(ScrollView(this).apply {
            // The card ends where the dua ends; the page background shows under it, and the two
            // buttons stay at the bottom of the screen.
            isFillViewport = false
            addView(words)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(this@DuaAfterAdhanActivity, 8f) }
        })

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(this@DuaAfterAdhanActivity, 8f) }
        }
        buttons.addView(button(R.string.dua_stop) {
            stop()
            finish()
        })
        buttons.addView(button(R.string.dua_hide) {
            // The screen goes away and the sound finishes on its own.
            moveTaskToBack(true)
        })
        root.addView(android.view.View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        })
        root.addView(buttons)
        return root
    }

    private fun button(textRes: Int, onClick: () -> Unit): MaterialButton =
        MaterialButton(this).apply {
            setText(textRes)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = Ui.dp(this@DuaAfterAdhanActivity, 4f)
                marginStart = Ui.dp(this@DuaAfterAdhanActivity, 4f)
            }
            setOnClickListener { onClick() }
        }

    private fun card(): MaterialCardView = MaterialCardView(this).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        radius = Ui.dp(this@DuaAfterAdhanActivity, 20f).toFloat()
        strokeWidth = Ui.dp(this@DuaAfterAdhanActivity, 1f)
        strokeColor = Ui.outline(this@DuaAfterAdhanActivity)
        setCardBackgroundColor(Ui.color(this@DuaAfterAdhanActivity, com.google.android.material.R.attr.colorSurfaceContainer))
        cardElevation = 0f
    }

    private fun content(card: MaterialCardView): LinearLayout {
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        card.addView(inner)
        return inner
    }

    private fun publish() {
        com.abobakerahmed.rafiq.core.AlarmNow.stream =
            com.abobakerahmed.rafiq.core.Notifications.attributesOf(this).volumeControlStream
        com.abobakerahmed.rafiq.core.AlarmNow.silence = {
            runCatching { player?.stop() }
            runCatching { finish() }
        }
        com.abobakerahmed.rafiq.core.AlarmNow.mute = { runCatching { player?.setVolume(0f, 0f) } }
        com.abobakerahmed.rafiq.core.AlarmNow.postpone = null
        com.abobakerahmed.rafiq.core.AlarmNow.playing = player != null
        com.abobakerahmed.rafiq.core.AlertSession.start(this)
    }

    private fun start() {
        player = runCatching {
            MediaPlayer.create(this, R.raw.dua_after_adhan).apply {
                setAudioAttributes(Notifications.attributesOf(this@DuaAfterAdhanActivity))
                setOnCompletionListener {
                    // The dua ends and the screen closes itself.
                    stop()
                    finish()
                }
                start()
            }
        }.getOrNull()
    }

    private fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }

    override fun onDestroy() {
        com.abobakerahmed.rafiq.core.AlarmNow.clear()
        runCatching { unregisterReceiver(closeReceiver) }
        stop()
        com.abobakerahmed.rafiq.core.AlertSession.stopIfSilent()
        super.onDestroy()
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
