package com.abobakerahmed.rafiq.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.abobakerahmed.rafiq.BuildConfig
import com.abobakerahmed.rafiq.R

/**
 * The launch screen: the app's own mark in the accent, its name, what it is and its version, then
 * his two lines at the foot. Everything follows the chosen theme, and the mark carries no plate
 * behind it, the way he asked.
 */
class SplashActivity : BaseActivity() {

    private val next = Handler(Looper.getMainLooper())
    private val go = Runnable {
        startActivity(MainActivity.intent(this))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Ui.color(this@SplashActivity, android.R.attr.colorBackground))
            setPadding(Ui.dp(this@SplashActivity, 28f), 0, Ui.dp(this@SplashActivity, 28f), Ui.dp(this@SplashActivity, 28f))
        }

        // The mark itself, monochrome in the accent, with nothing behind it.
        val mark = ImageView(this).apply {
            setImageResource(R.drawable.ic_rafiq_mark)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(this@SplashActivity))
            background = null
            layoutParams = LinearLayout.LayoutParams(
                Ui.dp(this@SplashActivity, 132f), Ui.dp(this@SplashActivity, 132f)
            ).apply { bottomMargin = Ui.dp(this@SplashActivity, 22f) }
        }
        val spacerTop = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        }
        root.addView(spacerTop)
        root.addView(mark)

        root.addView(TextView(this).apply {
            setText(R.string.app_name)
            textSize = 26f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(this@SplashActivity)
            setTextColor(Ui.onSurface(this@SplashActivity))
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            setText(R.string.app_tagline)
            textSize = 13f
            setTextColor(Ui.onSurfaceVariant(this@SplashActivity))
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@SplashActivity, 8f), 0, 0)
        })
        root.addView(TextView(this).apply {
            text = getString(R.string.version_fmt, com.abobakerahmed.rafiq.core.Updates.installedLabel(this@SplashActivity))
            textSize = 12f
            setTextColor(Ui.onSurfaceVariant(this@SplashActivity))
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@SplashActivity, 6f), 0, 0)
        })

        val spacerBottom = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        }
        root.addView(spacerBottom)
        root.addView(TextView(this).apply {
            setText(R.string.footer_dev)
            textSize = 12f
            setTextColor(Ui.primary(this@SplashActivity))
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            setText(R.string.footer_dua)
            textSize = 12f
            setTextColor(Ui.onSurfaceVariant(this@SplashActivity))
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@SplashActivity, 4f), 0, 0)
        })

        setContentView(root, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        next.postDelayed(go, 900L)
    }

    override fun onDestroy() {
        next.removeCallbacks(go)
        super.onDestroy()
    }

    companion object {
        fun intent(context: android.content.Context): Intent =
            Intent(context, SplashActivity::class.java)
    }
}
