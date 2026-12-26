package com.abobakerahmed.rafiq.ui.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Updater
import com.abobakerahmed.rafiq.ui.Ui
import java.io.File

/**
 * The update, downloaded in the background and installed from inside the app.
 *
 * The download itself belongs to Android's DownloadManager, so it keeps going when this screen is
 * closed or the app is swiped away, it resumes after a dropped connection, and the system shows its
 * notification with the percentage. This screen is only a window onto that download: it reads the
 * manager's state when it opens and while it is on screen, so coming back always shows where the
 * download has got to.
 *
 * A browser is never opened: the install intent is handed the file through a FileProvider. If
 * Android has not yet been told that this app may install packages, the screen says so and opens
 * that one switch instead of failing quietly.
 */
class UpdateActivity : com.abobakerahmed.rafiq.ui.BaseActivity() {

    companion object {
        private const val EXTRA_VERSION = "version"
        private const val EXTRA_URL = "url"

        fun intent(context: Context, version: String, url: String): Intent =
            Intent(context, UpdateActivity::class.java).apply {
                putExtra(EXTRA_VERSION, version)
                putExtra(EXTRA_URL, url)
            }
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var version: String
    private lateinit var url: String
    private lateinit var bar: ProgressBar
    private lateinit var status: TextView
    private lateinit var note: TextView
    private lateinit var action: com.google.android.material.button.MaterialButton
    private var file: File? = null

    private val poll = object : Runnable {
        override fun run() {
            val state = Updater.state(this@UpdateActivity)
            if (state != null && state.running) {
                showProgress(state.percent)
                handler.postDelayed(this, 700)
            } else {
                settle(state)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        version = intent.getStringExtra(EXTRA_VERSION).orEmpty()
        url = intent.getStringExtra(EXTRA_URL).orEmpty()
        setContentView(build())
        sync()
    }

    private fun build(): View {
        val ctx = this
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 20f), Ui.dp(ctx, 16f), Ui.dp(ctx, 16f))
            setBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurface))
        }
        root.addView(TextView(ctx).apply {
            text = getString(R.string.update_title)
            textSize = 20f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.primary(ctx))
            gravity = Gravity.CENTER
        })
        val card = com.google.android.material.card.MaterialCardView(
            ctx, null, com.google.android.material.R.attr.materialCardViewOutlinedStyle
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 18f) }
        }
        val inner = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 16f), Ui.dp(ctx, 14f), Ui.dp(ctx, 16f))
        }
        status = TextView(ctx).apply {
            text = getString(R.string.update_downloading_start, version)
            textSize = 14f
            setTextColor(Ui.onSurface(ctx))
            gravity = Gravity.CENTER
        }
        inner.addView(status)
        bar = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 14f) }
        }
        inner.addView(bar)
        note = TextView(ctx).apply {
            text = getString(R.string.update_background_note)
            textSize = 12f
            setTextColor(Ui.onSurfaceVariant(ctx))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8f) }
        }
        inner.addView(note)
        action = com.google.android.material.button.MaterialButton(
            ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = getString(R.string.update_install)
            textSize = 14f
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 14f) }
            setOnClickListener { onAction() }
        }
        inner.addView(action)
        card.addView(inner)
        root.addView(card)
        return root
    }

    /** Shows where the download is now: running, finished, failed, or not started at all. */
    private fun sync() {
        handler.removeCallbacks(poll)
        val state = Updater.state(this)
        when {
            state == null -> startDownload()
            state.running -> {
                showProgress(state.percent)
                handler.postDelayed(poll, 700)
            }
            else -> settle(state)
        }
    }

    private fun startDownload() {
        if (url.isBlank()) {
            status.text = getString(R.string.update_download_failed)
            showRetry()
            return
        }
        action.visibility = View.GONE
        showProgress(0)
        val id = Updater.enqueue(this, url, getString(R.string.update_title))
        if (id == null) {
            status.text = getString(R.string.update_download_failed)
            showRetry()
            return
        }
        handler.postDelayed(poll, 700)
    }

    private fun showProgress(percent: Int) {
        bar.progress = percent
        status.text = getString(
            R.string.update_downloading, version,
            com.abobakerahmed.rafiq.core.TimeFmt.digits(percent.toString())
        )
        action.visibility = View.GONE
    }

    private fun settle(state: Updater.State?) {
        handler.removeCallbacks(poll)
        if (state != null && state.done) {
            val done = Updater.target(this)
            if (done.exists() && done.length() > 0) {
                file = done
                bar.progress = 100
                status.text = getString(R.string.update_downloaded, version)
                showInstall()
                return
            }
        }
        file = null
        bar.progress = 0
        status.text = getString(R.string.update_download_failed)
        showRetry()
    }

    private fun showRetry() {
        action.text = getString(R.string.update_retry)
        action.visibility = View.VISIBLE
        action.tag = "retry"
    }

    private fun showInstall() {
        if (!Updater.canInstall(this)) {
            // Android's one-time switch, said plainly rather than failing silently.
            status.text = getString(R.string.update_need_permission)
            action.text = getString(R.string.update_open_install_setting)
            action.tag = "permission"
        } else {
            action.text = getString(R.string.update_install)
            action.tag = "install"
        }
        action.visibility = View.VISIBLE
    }

    private fun onAction() {
        when (action.tag) {
            "retry" -> {
                Updater.cancel(this)
                startDownload()
            }
            "permission" -> runCatching { startActivity(Updater.installSettings(this)) }
            else -> {
                val f = file ?: return
                if (!Updater.canInstall(this)) {
                    showInstall()
                    return
                }
                if (Updater.install(this, f)) {
                    status.text = getString(R.string.update_installing)
                } else {
                    status.text = getString(R.string.update_no_installer)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Back from the permission switch or from anywhere else: read the download's real state.
        sync()
    }

    override fun onPause() {
        handler.removeCallbacks(poll)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        // The download is Android's, not this screen's: leaving never cancels it.
        super.onDestroy()
    }
}
