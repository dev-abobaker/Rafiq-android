package com.abobakerahmed.rafiq.ui.agenda

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.fragment.app.Fragment
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Dates
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.Reminder
import com.abobakerahmed.rafiq.core.Reminders
import com.abobakerahmed.rafiq.core.SoundStore
import com.abobakerahmed.rafiq.core.TimeFmt
import com.abobakerahmed.rafiq.ui.MainActivity
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Calendar

/**
 * The Islamic agenda: the day's date and the way to add a reminder on one row, then every
 * reminder as its own card with its pattern, its next time, its days and its switch.
 */
class AgendaFragment : Fragment(), com.abobakerahmed.rafiq.ui.PageRebuild {
    /** Builds this page again where it stands, from the resources as they are now. */
    override fun rebuildPage() {
        runCatching { onViewCreated(requireView(), null) }
    }


    private lateinit var prefs: Prefs
    private lateinit var container: LinearLayout

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        prefs = Prefs(ctx)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.color(ctx, android.R.attr.colorBackground))
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), 0)
        }
        root.addView(headerCard())
        root.addView(dateAndAddRow())
        val scroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            isFillViewport = true
            clipToPadding = false
            setPadding(0, Ui.dp(ctx, 2f), 0, Ui.dp(ctx, 8f))
        }
        this.container = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(this.container)
        root.addView(scroll)
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        Reminders.dropDuhaDefault(prefs)
        Reminders.seedSuhoor(requireContext(), prefs)
        renderReminders()
    }

    override fun onResume() {
        super.onResume()
        renderReminders()
    }

    // ---------- pieces ----------

    private fun card(topMargin: Float = 8f): Pair<MaterialCardView, LinearLayout> {
        val ctx = requireContext()
        val card = MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { this.topMargin = Ui.dp(ctx, topMargin) }
            radius = Ui.dp(ctx, 20f).toFloat()
            strokeWidth = Ui.dp(ctx, 1f)
            strokeColor = Ui.outline(ctx)
            setCardBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer))
            cardElevation = 0f
        }
        val inner = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 10f), Ui.dp(ctx, 14f), Ui.dp(ctx, 10f))
        }
        card.addView(inner)
        return card to inner
    }

    private fun icon(res: Int, size: Int, tint: Int): ImageView {
        val ctx = requireContext()
        return ImageView(ctx).apply {
            setImageResource(res)
            imageTintList = android.content.res.ColorStateList.valueOf(tint)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, size.toFloat()), Ui.dp(ctx, size.toFloat()))
        }
    }

    private fun headerCard(): View {
        val ctx = requireContext()
        // The shared band, with this page's own controls.
        return com.abobakerahmed.rafiq.ui.Headers.build(
            ctx, R.string.agenda_title_full, R.drawable.ic_bell,
            trailing = emptyList()
        )
    }

    /** The date card and the add card, side by side, the add card the smaller of the two. */
    private fun dateAndAddRow(): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8f) }
        }
        // The date card and the add card are one pair, so they take the same compact height.
        val pairHeight = Ui.dp(ctx, 52f)
        val (dateCard, dateInner) = card(0f)
        dateCard.layoutParams = LinearLayout.LayoutParams(0, pairHeight, 1.9f)
        dateCard.setContentPadding(0, 0, 0, 0)
        // The pair is 52dp tall, so the date column drops the card's own padding to fit both lines.
        dateInner.setPadding(0, 0, 0, 0)
        val dateColumn = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            // The two dates sit in the middle of their card, not against its right edge.
            gravity = Gravity.CENTER_VERTICAL or Gravity.CENTER_HORIZONTAL
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 2f), Ui.dp(ctx, 12f), Ui.dp(ctx, 2f))
        }
        // Both dates, the Gregorian over the Hijri, small and in the accent he chose.
        dateColumn.addView(TextView(ctx).apply {
            text = gregorianLine()
            textSize = 11f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.primary(ctx))
            gravity = Gravity.CENTER
            maxLines = 1
        })
        dateColumn.addView(TextView(ctx).apply {
            text = hijriLine()
            textSize = 11f
            setTextColor(Ui.primary(ctx))
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(ctx, 2f), 0, 0)
            maxLines = 1
        })
        dateInner.addView(dateColumn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT
        ))
        val (addCard, addInner) = card(0f)
        // The add card comes first in the row, which puts it on the right in Arabic, with the dates
        // after it, as he asked.
        addCard.layoutParams = LinearLayout.LayoutParams(0, pairHeight, 1f).apply {
            marginEnd = Ui.dp(ctx, 8f)
        }
        addCard.isClickable = true
        addCard.setOnClickListener { openEditor(-1L) }
        val addBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 4f), Ui.dp(ctx, 6f), Ui.dp(ctx, 4f))
        }
        addBox.addView(icon(R.drawable.ic_plus, 22, Ui.primary(ctx)))
        addInner.addView(addBox)
        row.addView(addCard)
        row.addView(dateCard)
        return row
    }

    /** "٥ رجب ١٤٤٨ هـ" on its own line. */
    /** A reminder's label, with the seeded suhoor one named in the app's own language. */
    private fun labelOf(reminder: com.abobakerahmed.rafiq.core.Reminder): String =
        if (reminder.id == com.abobakerahmed.rafiq.core.Reminders.SUHOOR_ID) getString(R.string.suhoor_label)
        else reminder.label.ifBlank { getString(R.string.reminder_default_label) }

    private fun hijriLine(): String = Dates.hijri(Calendar.getInstance(), prefs.hijriOffset)

    /** "الثلاثاء، ١٥ ديسمبر ٢٠٢٦" on the line under it. */
    private fun gregorianLine(): String {
        val cal = Calendar.getInstance()
        val day = TimeFmt.digits(
            cal.get(Calendar.DAY_OF_MONTH).toString() + " " +
                Dates.gregorianMonthName(cal.get(Calendar.MONTH)) + " " + cal.get(Calendar.YEAR)
        )
        return Dates.weekday(cal) + Dates.separator() + day
    }

    private fun showAgendaMenu(anchor: View) {
        val popup = com.abobakerahmed.rafiq.ui.Dialogs.menu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, getString(R.string.settings_notifications))
        popup.menu.add(0, 2, 1, getString(R.string.settings_sounds))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> com.abobakerahmed.rafiq.ui.QuickPicks.prayerAlerts(requireContext())
                else -> com.abobakerahmed.rafiq.ui.QuickPicks.alertTone(requireContext())
            }
            true
        }
        popup.show()
    }

    // ---------- the reminders ----------

    private fun renderReminders() {
        if (!isAdded) return
        container.removeAllViews()
        val list = Reminders.all(prefs)
        if (list.isEmpty()) {
            val (card, inner) = card()
            inner.addView(TextView(requireContext()).apply {
                setText(R.string.reminder_empty)
                textSize = 13f
                // The message sits centred in its card, in the faded ink, as every empty list does.
                gravity = android.view.Gravity.CENTER
                setTextColor(Ui.onSurfaceVariant(requireContext()))
                setPadding(0, Ui.dp(requireContext(), 12f), 0, Ui.dp(requireContext(), 12f))
            })
            container.addView(card)
            return
        }
        for (reminder in list) container.addView(reminderCard(reminder))
    }

    private fun reminderCard(reminder: Reminder): View {
        val ctx = requireContext()
        val (card, inner) = card()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val column = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(icon(
            if (reminder.enabled) R.drawable.ic_bell else R.drawable.ic_bell_off,
            17,
            if (reminder.enabled) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx)
        ))
        head.addView(TextView(ctx).apply {
            text = labelOf(reminder)
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            textSize = 15f
            setTextColor(if (reminder.enabled) Ui.onSurface(ctx) else Ui.onSurfaceVariant(ctx))
            setPadding(Ui.dp(ctx, 8f), 0, 0, 0)
        })
        column.addView(head)
        val clock = Reminders.nextAt(ctx, prefs, reminder.copy(enabled = true), System.currentTimeMillis())
        // A clock reminder already reads as its time; a prayer-relative one needs the next time.
        val whenText = Reminders.patternSummary(ctx, reminder) +
            (if (clock != null && reminder.isPrayerRelative) " - " + TimeFmt.clock(TimeFmt.minutesInZone(prefs, clock)) else "")
        column.addView(TextView(ctx).apply {
            text = whenText
            textSize = 12f
            setTextColor(Ui.onSurfaceVariant(ctx))
            setPadding(0, Ui.dp(ctx, 3f), 0, 0)
        })
        column.addView(TextView(ctx).apply {
            text = Reminders.repeatSummary(ctx, reminder)
            textSize = 11f
            setTextColor(Ui.onSurfaceVariant(ctx))
            setPadding(0, Ui.dp(ctx, 2f), 0, 0)
        })
        row.addView(column, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Ui.neutralSwitch(ctx, reminder.enabled).apply {
            setOnCheckedChangeListener { _, value -> toggle(reminder, value) }
        })
        inner.addView(row)
        card.isClickable = true
        card.setOnClickListener { openEditor(reminder.id) }
        card.setOnLongClickListener {
            com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
                .setTitle(R.string.reminder_delete_confirm)
                .setPositiveButton(R.string.reminder_delete) { _, _ ->
                    Reminders.remove(prefs, reminder.id)
                    com.abobakerahmed.rafiq.core.ReminderScheduler.arm(ctx)
                    renderReminders()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
            true
        }
        return card
    }

    private fun toggle(reminder: Reminder, on: Boolean) {
        val now = System.currentTimeMillis()
        var at = reminder.at
        if (on && !reminder.isPrayerRelative && !reminder.isRepeating && at <= now) {
            at = Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, reminder.hour)
                set(Calendar.MINUTE, reminder.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
            }.timeInMillis
        }
        Reminders.upsert(prefs, reminder.copy(enabled = on, at = at))
        com.abobakerahmed.rafiq.core.ReminderScheduler.arm(requireContext())
        renderReminders()
    }

    private fun openEditor(id: Long) {
        startActivity(ReminderEditorActivity.intent(requireContext(), id))
    }
}
