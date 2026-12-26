package com.abobakerahmed.rafiq.ui.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.CrashLog
import com.abobakerahmed.rafiq.ui.BaseActivity
import com.abobakerahmed.rafiq.ui.Fonts
import com.abobakerahmed.rafiq.ui.Headers
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

/**
 * «سجل الأعطال» as a page, not a window. It carries the one header every page carries, then the
 * four things he asked for in this order — «تحديد»، «تحديد الكل»، «إلغاء تحديد»، «حذف» — then the
 * records, then one line of two buttons with a gap between them: «إرسال التقرير» and «إلغاء».
 *
 * A tap opens a record. A long press starts a selection, and from then on a tap adds and removes.
 * The record itself opens on this same page, so nothing about the crash log is a pop-up any more.
 */
class CrashActivity : BaseActivity() {

    companion object {
        fun intent(context: Context): Intent = Intent(context, CrashActivity::class.java)
    }

    private lateinit var root: LinearLayout
    private lateinit var rows: LinearLayout
    private lateinit var sendButton: MaterialButton
    private lateinit var cancelButton: MaterialButton
    private lateinit var barCells: LinearLayout

    /** The records on the phone, newest first, as the page last read them. */
    private var traces: List<String> = emptyList()

    /** The records he has picked, by their place in [traces]. */
    private val selected = LinkedHashSet<Int>()

    /** The record open on this page, or null while the list is showing. */
    private var open: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        build()
    }

    // ---------- the page ----------

    /** The whole page, from the header down, in the state it is in: the list, or one record. */
    private fun build() {
        val ctx = this
        traces = CrashLog.traces(ctx)
        // A record that is no longer there cannot stay open.
        open?.let { name -> if (name !in traces) open = null }
        selected.removeAll { it >= traces.size }
        if (open != null) selected.clear()

        root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.color(ctx, android.R.attr.colorBackground))
            val side = Ui.dp(ctx, 8f)
            setPadding(side, Ui.dp(ctx, 8f), side, Ui.dp(ctx, 6f))
        }
        // The one header every page of this app has.
        root.addView(
            Headers.build(
                ctx,
                open?.let { label(it) } ?: getString(R.string.crash_log),
                R.drawable.ic_list,
                trailing = listOf(Headers.control(ctx, R.drawable.ic_chevron) { back() })
            )
        )
        if (open == null) {
            root.addView(actionBar())
        }
        root.addView(body(), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(footer())
        setContentView(root)
        paintSelection()
    }

    /** The four options, in his order, on one bar of their own under the header. */
    private fun actionBar(): View {
        val ctx = this
        val card = MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 6f) }
            setCardBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer))
            radius = Ui.dp(ctx, 20f).toFloat()
            strokeWidth = Ui.dp(ctx, 1f)
            strokeColor = Ui.outline(ctx)
            cardElevation = 0f
            setContentPadding(0, 0, 0, 0)
        }
        barCells = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(ctx, 46f)
        }
        val options = listOf(
            R.string.crash_select to { pickNewest() },
            R.string.select_all_text to { selectAll() },
            R.string.crash_select_none to { clearSelection() },
            R.string.reminder_delete to { deleteSelected() }
        )
        for ((index, option) in options.withIndex()) {
            if (index > 0) barCells.addView(View(ctx).apply {
                setBackgroundColor(Ui.outline(ctx))
                alpha = 0.6f
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 1f), Ui.dp(ctx, 20f))
            })
            barCells.addView(TextView(ctx).apply {
                setText(option.first)
                textSize = 12.5f
                typeface = Fonts.bold(ctx)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(Ui.dp(ctx, 2f), Ui.dp(ctx, 10f), Ui.dp(ctx, 2f), Ui.dp(ctx, 10f))
                isClickable = true
                isFocusable = true
                setOnClickListener { option.second() }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        card.addView(barCells, android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        return card
    }

    /** The records, or the one record that is open. */
    private fun body(): View {
        val ctx = this
        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
        }
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, Ui.dp(ctx, 6f))
        }
        scroll.addView(column)
        val name = open
        if (name != null) {
            column.addView(card().apply {
                (getChildAt(0) as LinearLayout).addView(TextView(ctx).apply {
                    text = CrashLog.read(ctx, name) ?: getString(R.string.crash_log_none)
                    textSize = 11.5f
                    setTextColor(Ui.onSurface(ctx))
                    setTextIsSelectable(true)
                    setPadding(
                        Ui.dp(ctx, 6f), Ui.dp(ctx, 8f), Ui.dp(ctx, 6f), Ui.dp(ctx, 8f)
                    )
                })
            })
            return scroll
        }
        val list = card()
        rows = list.getChildAt(0) as LinearLayout
        if (traces.isEmpty()) {
            rows.addView(TextView(ctx).apply {
                setText(R.string.crash_log_none)
                textSize = 13f
                setTextColor(Ui.onSurfaceVariant(ctx))
                setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 14f), Ui.dp(ctx, 8f), Ui.dp(ctx, 14f))
            })
        }
        for ((index, file) in traces.withIndex()) {
            rows.addView(recordRow(index, file))
        }
        column.addView(list)
        return scroll
    }

    /** One record on its own row: a tap opens it, a long press starts picking records. */
    private fun recordRow(index: Int, file: String): View {
        val ctx = this
        return TextView(ctx).apply {
            text = label(file)
            textSize = 13.5f
            setTextColor(Ui.onSurface(ctx))
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 12f), Ui.dp(ctx, 12f), Ui.dp(ctx, 12f))
            // A little air between one record and the next, so two records picked side by side are
            // two blocks and never one tall block with a notch in it.
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 3f) }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (selected.isEmpty()) {
                    open = file
                    build()
                } else {
                    toggle(index)
                }
            }
            setOnLongClickListener {
                toggle(index)
                true
            }
        }
    }

    /** The two buttons he asked for, on one line, with a gap between them. */
    private fun footer(): View {
        val ctx = this
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(ctx, 4f), 0, 0)
        }
        sendButton = button(getString(R.string.crash_send), filled = true) { sendSelected() }
        cancelButton = button(getString(R.string.cancel), filled = false) { back() }
        row.addView(sendButton)
        row.addView(cancelButton)
        return row
    }

    private fun button(label: String, filled: Boolean, onClick: () -> Unit): MaterialButton {
        val ctx = this
        return MaterialButton(ctx).apply {
            text = label
            textSize = 13f
            isAllCaps = false
            backgroundTintList = android.content.res.ColorStateList.valueOf(
                if (filled) Ui.primary(ctx) else Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer)
            )
            setTextColor(if (filled) Ui.onAccent(ctx) else Ui.primary(ctx))
            if (!filled) {
                strokeWidth = Ui.dp(ctx, 1.2f)
                setStrokeColor(android.content.res.ColorStateList.valueOf(Ui.primary(ctx)))
            } else {
                strokeWidth = 0
            }
            cornerRadius = Ui.dp(ctx, 24f)
            insetTop = 0
            insetBottom = 0
            layoutParams = LinearLayout.LayoutParams(0, Ui.dp(ctx, 48f), 1f).apply {
                // The gap between the two, and the same air at the ends of the line.
                marginStart = Ui.dp(ctx, 4f)
                marginEnd = Ui.dp(ctx, 4f)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun card(): MaterialCardView {
        val ctx = this
        return MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 6f) }
            setCardBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer))
            radius = Ui.dp(ctx, 20f).toFloat()
            strokeWidth = Ui.dp(ctx, 1f)
            strokeColor = Ui.outline(ctx)
            cardElevation = 0f
            val inner = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(
                    Ui.dp(ctx, 10f), Ui.dp(ctx, 4f), Ui.dp(ctx, 10f), Ui.dp(ctx, 4f)
                )
            }
            addView(inner)
        }
    }

    // ---------- what the four options do ----------

    /** «تحديد»: the newest record is the one picked, so a selection starts without a long press. */
    private fun pickNewest() {
        if (traces.isEmpty()) return
        if (selected.isEmpty()) selected.add(0)
        paintSelection()
    }

    private fun selectAll() {
        selected.clear()
        selected.addAll(traces.indices)
        paintSelection()
    }

    private fun clearSelection() {
        selected.clear()
        paintSelection()
    }

    private fun toggle(index: Int) {
        if (!selected.add(index)) selected.remove(index)
        paintSelection()
    }

    private fun deleteSelected() {
        if (selected.isEmpty()) return
        val names = selected.mapNotNull { traces.getOrNull(it) }
        CrashLog.delete(this, names)
        selected.clear()
        android.widget.Toast.makeText(this, R.string.crash_deleted, android.widget.Toast.LENGTH_SHORT).show()
        build()
    }

    /** «إرسال التقرير»: every picked record, one after the other, through the system's chooser. */
    private fun sendSelected() {
        val names = if (open != null) listOfNotNull(open) else selected.mapNotNull { traces.getOrNull(it) }
        if (names.isEmpty()) return
        val body = names.mapNotNull { name ->
            CrashLog.read(this, name)?.let { label(name) + "\n" + it }
        }.joinToString("\n\n")
        runCatching {
            startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, names.joinToString(", ") { label(it) })
                        putExtra(Intent.EXTRA_TEXT, body)
                    },
                    getString(R.string.crash_log)
                )
            )
        }
    }

    /** Back one step: the open record closes onto the list, and the list closes the page. */
    private fun back() {
        if (open != null) {
            open = null
            build()
            return
        }
        finish()
    }

    override fun onBackPressed() {
        back()
    }

    /** What is picked is the accent block; what can be pressed is the accent word. */
    private fun paintSelection() {
        if (!::rows.isInitialized) return
        val ctx = this
        for (index in 0 until rows.childCount) {
            val view = rows.getChildAt(index) as? TextView ?: continue
            val picked = selected.contains(index)
            view.background = if (picked) Ui.rounded(Ui.primary(ctx), 12f, ctx) else null
            view.setTextColor(if (picked) Ui.onAccent(ctx) else Ui.onSurface(ctx))
        }
        if (::barCells.isInitialized) {
            val anyPicked = selected.isNotEmpty()
            val anyRecord = traces.isNotEmpty()
            val states = listOf(true, anyRecord, anyPicked, anyPicked)
            var cell = 0
            for (index in 0 until barCells.childCount) {
                val view = barCells.getChildAt(index)
                if (view !is TextView) continue
                val on = states.getOrElse(cell) { true }
                view.setTextColor(if (on) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx))
                view.alpha = if (on) 1f else 0.45f
                view.isEnabled = on
                cell++
            }
        }
        if (::sendButton.isInitialized) {
            val on = if (open != null) true else selected.isNotEmpty()
            sendButton.isEnabled = on
            sendButton.alpha = if (on) 1f else 0.45f
        }
    }

    /** «2026-12-25 20:21» out of the record's own file name. */
    private fun label(file: String): String {
        val stamp = file.removePrefix("rafiq-crash-").removeSuffix(".txt")
        val parts = stamp.split("-")
        if (parts.size < 2 || parts[0].length < 8 || parts[1].length < 4) return file
        val day = parts[0]
        val time = parts[1]
        return day.substring(0, 4) + "-" + day.substring(4, 6) + "-" + day.substring(6, 8) +
            " " + time.substring(0, 2) + ":" + time.substring(2, 4)
    }
}
