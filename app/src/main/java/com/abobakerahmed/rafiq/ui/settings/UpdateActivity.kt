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
 * The update, downloaded inside the app and installed from inside the app.
 *
 * A browser is never opened: the file comes down with its progress shown here, and the install
 * intent is handed the file through a FileProvider. If Android has not yet been told that this app
 * may install packages, the screen says so and opens that one switch instead of failing quietly.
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
    private lateinit var action: com.google.android.material.button.MaterialButton
    private var file: File? = null
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        version = intent.getStringExtra(EXTRA_VERSION).orEmpty()
        url = intent.getStringExtra(EXTRA_URL).orEmpty()
        setContentView(build())
        start()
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

    private fun start() {
        if (url.isBlank()) {
            status.text = getString(R.string.update_download_failed)
            showRetry()
            return
        }
        busy = true
        action.visibility = View.GONE
        status.text = getString(R.string.update_downloading_start, version)
        bar.progress = 0
        Updater.download(
            this, url,
            onProgress = { sent, total ->
                handler.post {
                    if (total > 0) {
                        val percent = ((sent * 100) / total).toInt().coerceIn(0, 100)
                        bar.progress = percent
                        status.text = getString(
                            R.string.update_downloading, version,
                            com.abobakerahmed.rafiq.core.TimeFmt.digits(percent.toString())
                        )
                    }
                }
            },
            onDone = { done ->
                handler.post {
                    busy = false
                    file = done
                    if (done == null) {
                        bar.progress = 0
                        status.text = getString(R.string.update_download_failed)
                        showRetry()
                    } else {
                        bar.progress = 100
                        status.text = getString(R.string.update_downloaded, version)
                        showInstall()
                    }
                }
            }
        )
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
            "retry" -> start()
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
        // Coming back from the permission switch: the button becomes install again.
        if (!busy && file != null && file?.exists() == true) showInstall()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        // A half-downloaded file is never left behind.
        if (busy) Updater.clear(this)
        super.onDestroy()
    }
}
