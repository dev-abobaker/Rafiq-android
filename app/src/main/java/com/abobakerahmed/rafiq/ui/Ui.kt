package com.abobakerahmed.rafiq.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.abobakerahmed.rafiq.R

object Ui {

    fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun color(context: Context, attr: Int, fallback: Int = Color.GRAY): Int {
        val ta = context.obtainStyledAttributes(intArrayOf(attr))
        val c = ta.getColor(0, fallback)
        ta.recycle()
        return c
    }

    fun primary(context: Context) = color(context, com.google.android.material.R.attr.colorPrimary)
    fun onSurface(context: Context) = color(context, com.google.android.material.R.attr.colorOnSurface)
    fun onSurfaceVariant(context: Context) = color(context, com.google.android.material.R.attr.colorOnSurfaceVariant)
    fun primaryContainer(context: Context) = color(context, com.google.android.material.R.attr.colorPrimaryContainer)
    fun outline(context: Context) = color(context, com.google.android.material.R.attr.colorOutlineVariant)
    fun surfaceHigh(context: Context) = color(context, com.google.android.material.R.attr.colorSurfaceContainerHigh)

    fun rounded(color: Int, radiusDp: Float, context: Context): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(context, radiusDp).toFloat()
            setColor(color)
        }

    /** The one toggle used everywhere: light neutral track with a dark thumb when on, no accent. */
    fun neutralSwitch(context: Context, checked: Boolean): com.google.android.material.materialswitch.MaterialSwitch =
        com.google.android.material.materialswitch.MaterialSwitch(context).apply {
            isChecked = checked
            val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            val bg = color(context, android.R.attr.colorBackground)
            val light = onSurface(context)
            val off = onSurfaceVariant(context)
            val accent = primary(context)
            trackTintList = android.content.res.ColorStateList(states, intArrayOf(accent, surfaceHigh(context)))
            trackDecorationTintList = android.content.res.ColorStateList(states, intArrayOf(accent, outline(context)))
            thumbTintList = android.content.res.ColorStateList(states, intArrayOf(bg, off))
        }

    fun tint(textView: TextView, color: Int) = textView.setTextColor(color)

    fun withAlpha(color: Int, alpha: Int): Int = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    fun hairline(context: Context): View = View(context).apply {
        layoutParams = android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 1f)
        )
        setBackgroundColor(ContextCompat.getColor(context, R.color.outline_light))
    }
}

/**
 * One header band for the whole app: every top-level screen's header card is this tall and starts
 * this far from the top, so moving between tabs never shifts the content up or down.
 */
object Headers {
    const val HEIGHT_DP = 64f
    const val TOP_DP = 0f
    const val TITLE_SP = 20f
    const val ICON_DP = 20f
    const val PAD_START_DP = 12f
    const val PAD_END_DP = 8f
    const val GAP_DP = 10f
    const val RADIUS_DP = 20f
    const val GAP_BELOW_DP = 10f
    const val TAG = "page_header"

    /** The one gear: the settings header and the settings tab both draw this, so they cannot drift. */
    const val SETTINGS_ICON = com.abobakerahmed.rafiq.R.drawable.ic_gear_solid

    /**
     * The one header band. Every page that has a header calls this, so the card's top edge, its
     * height, the icon box and the title's baseline are the same coordinates on every screen: the
     * padding, the gap and the text size all come from the constants above, never from the page.
     */
    fun build(
        context: android.content.Context,
        titleRes: Int,
        iconRes: Int,
        trailing: List<android.view.View> = emptyList(),
        leading: android.view.View? = null
    ): com.google.android.material.card.MaterialCardView {
        val card = com.google.android.material.card.MaterialCardView(context).apply {
            tag = TAG
            // The gap under the band belongs to the band, so no page can leave the card below it
            // stuck to the header, whether or not that page remembers to space its own cards.
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(context, HEIGHT_DP)
            ).apply {
                topMargin = Ui.dp(context, TOP_DP)
                bottomMargin = Ui.dp(context, GAP_BELOW_DP)
            }
            radius = Ui.dp(context, RADIUS_DP).toFloat()
            strokeWidth = Ui.dp(context, 1f)
            strokeColor = Ui.outline(context)
            setCardBackgroundColor(Ui.color(context, com.google.android.material.R.attr.colorSurfaceContainer))
            cardElevation = 0f
            setContentPadding(0, 0, 0, 0)
        }
        val row = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(
                Ui.dp(context, PAD_START_DP), 0, Ui.dp(context, PAD_END_DP), 0
            )
        }
        if (leading != null) row.addView(leading)
        row.addView(android.widget.ImageView(context).apply {
            setImageResource(iconRes)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(context))
            layoutParams = android.widget.LinearLayout.LayoutParams(
                Ui.dp(context, ICON_DP), Ui.dp(context, ICON_DP)
            )
        })
        row.addView(android.widget.TextView(context).apply {
            setText(titleRes)
            // The app's own font, like every other title: the calligraphic face is for the mushaf.
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(context)
            textSize = TITLE_SP
            // Room above and below the letters: the app face has tall descenders, and with the
            // padding switched off the bottom of a letter such as ج or ي was being clipped.
            includeFontPadding = true
            gravity = android.view.Gravity.CENTER_VERTICAL
            setTextColor(Ui.primary(context))
            setPadding(
                Ui.dp(context, GAP_DP), Ui.dp(context, 4f), 0, Ui.dp(context, 4f)
            )
            layoutParams = android.widget.LinearLayout.LayoutParams(
                0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        })
        for (view in trailing) row.addView(view)
        card.addView(row, android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT
        ))
        return card
    }

    /** A trailing control sized and tinted like the header's own icon. */
    fun control(context: android.content.Context, iconRes: Int, onClick: ((android.view.View) -> Unit)? = null): android.widget.ImageView =
        android.widget.ImageView(context).apply {
            setImageResource(iconRes)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(context))
            val pad = Ui.dp(context, 2f)
            setPadding(pad, pad, pad, pad)
            layoutParams = android.widget.LinearLayout.LayoutParams(
                Ui.dp(context, 24f), Ui.dp(context, 24f)
            ).apply { marginStart = Ui.dp(context, 4f) }
            if (onClick != null) {
                isClickable = true
                setOnClickListener { onClick(it) }
            }
        }
}
