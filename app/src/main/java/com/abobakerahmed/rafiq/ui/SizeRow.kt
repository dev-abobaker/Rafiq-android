package com.abobakerahmed.rafiq.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.abobakerahmed.rafiq.R

/**
 * The one size control: a label, the percentage, a bar and a − / + pair.
 *
 * The settings screen and the mushaf's own size dialog both build this row, so the two cannot
 * disagree about the scale or about what a drag does. The dialog used to carry its own bar, and its
 * progress was divided by the step a second time, so a drag mapped 0..15 onto 50% and 60% only: the
 * bar went up while the page went down, and the number in settings never reached the page.
 *
 * [min], [max] and [step] are in percent; the bar's own scale is 0..(max-min)/step and the value it
 * reports is always min + progress * step, the same arithmetic the settings row always used.
 */
object SizeRow {

    /**
     * What a drag to this bar position means. The bar carries one unit per unit of the value, so a
     * drag moves the number by one; the two buttons beside it are the ones that move it by five.
     * Kept here as its own function so the mapping can be checked without a finger.
     */
    fun draggedValue(min: Int, progress: Int): Int = min + progress

    fun build(
        ctx: Context,
        label: String?,
        value: Int,
        min: Int,
        max: Int,
        step: Int,
        onChange: (Int) -> Unit
    ): View {
        var current = value.coerceIn(min, max)
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 8f), Ui.dp(ctx, 12f), Ui.dp(ctx, 6f))
        }
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (!label.isNullOrEmpty()) {
            head.addView(TextView(ctx).apply {
                text = label
                setTextAppearance(R.style.TextAppearance_Rafiq_Body)
                setTextColor(Ui.onSurface(ctx))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        val valueText = TextView(ctx).apply {
            text = ctx.getString(R.string.percent_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(current))
            setTextAppearance(R.style.TextAppearance_Rafiq_Body)
            setTextColor(Ui.onSurfaceVariant(ctx))
            if (label.isNullOrEmpty()) {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                gravity = Gravity.END
            }
        }
        head.addView(valueText)
        box.addView(head)

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(ctx, 4f), 0, 0)
        }
        // His rule for every slider: the bar itself moves one unit at a time, and the two buttons
        // beside it move five. The bar's own scale is therefore one step per unit, not one step per
        // five, which is what made a drag jump in fives.
        val bar = android.widget.SeekBar(ctx).apply {
            this.max = max - min
            progress = (current - min).coerceIn(0, this.max)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        fun setValue(next: Int, fromBar: Boolean) {
            val clamped = next.coerceIn(min, max)
            if (clamped == current) return
            current = clamped
            valueText.text = ctx.getString(R.string.percent_fmt, com.abobakerahmed.rafiq.core.TimeFmt.digits(current))
            if (!fromBar) bar.progress = (current - min).coerceIn(0, bar.max)
            onChange(current)
        }
        bar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) setValue(draggedValue(min, progress), true)
            }

            override fun onStartTrackingTouch(sb: android.widget.SeekBar?) {}

            override fun onStopTrackingTouch(sb: android.widget.SeekBar?) {}
        })
        fun sideButton(text: String, delta: Int) = com.google.android.material.button.MaterialButton(ctx).apply {
            this.text = text
            textSize = 17f
            minWidth = 0
            minimumWidth = 0
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 36f), Ui.dp(ctx, 32f))
            setOnClickListener { setValue(current + delta, false) }
        }
        row.addView(sideButton("−", -step))
        row.addView(bar)
        row.addView(sideButton("+", step))
        box.addView(row)
        return box
    }
}
