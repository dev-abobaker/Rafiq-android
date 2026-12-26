package com.abobakerahmed.rafiq.ui.calendar

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Accent
import com.abobakerahmed.rafiq.core.Dates
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.SoundStore
import com.abobakerahmed.rafiq.core.TimeFmt
import com.abobakerahmed.rafiq.core.UserOccasion
import com.abobakerahmed.rafiq.ui.BaseActivity
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Calendar
import java.util.UUID

/**
 * The occasion screen: its name, whether it lasts the whole day, from and to, how it repeats, its
 * tone and the colour it carries on the calendar. The header and the save button stay put; only the
 * cards between them scroll.
 */
class OccasionEditorActivity : BaseActivity() {

    companion object {
        private const val EXTRA_ID = "occasion_id"
        private const val EXTRA_DAY = "occasion_day"

        fun intent(context: Context, id: String?, dayMillis: Long): Intent =
            Intent(context, OccasionEditorActivity::class.java)
                .putExtra(EXTRA_ID, id)
                .putExtra(EXTRA_DAY, dayMillis)
    }

    private lateinit var prefs: Prefs
    private lateinit var container: LinearLayout
    private var existing: UserOccasion? = null

    private var id = ""
    private var name = ""
    private var allDay = false

    /** «تفعيل صوت التنبيه»: on by default, off means the alert shows itself without ringing. */
    private var soundOn = true
    private var from = System.currentTimeMillis()
    private var to = System.currentTimeMillis() + 3_600_000L
    private var repeat = UserOccasion.ONCE

    /** How the occasion is timed: all day, a clock time, or a prayer moved by some minutes. */
    private var timing = 0
    private var prayerKey = "dhuhr"
    private var prayerMinutes = 60
    private var tone = SoundStore.BUNDLED_RAFIQ
    private var colour = Accent.GOLD.name
    private var preview: android.media.MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        val wanted = intent.getStringExtra(EXTRA_ID)
        existing = wanted?.let { key -> UserOccasion.all(this).firstOrNull { it.id == key } }
        val day = intent.getLongExtra(EXTRA_DAY, System.currentTimeMillis())
        existing?.let { o ->
            id = o.id; name = o.title; allDay = o.allDay; from = o.from; to = o.to
            repeat = o.repeat; tone = o.tone.ifBlank { SoundStore.BUNDLED_RAFIQ }; colour = o.colour
            timing = when {
                o.prayer != null && o.minutes < 0 -> 2
                o.prayer != null -> 3
                o.allDay -> 0
                else -> 1
            }
            o.prayer?.let { prayerKey = it }
            if (o.minutes != 0) prayerMinutes = kotlin.math.abs(o.minutes)
            soundOn = o.soundOn
        } ?: run {
            id = UUID.randomUUID().toString()
            val start = Calendar.getInstance().apply {
                timeInMillis = day
                set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            from = start.timeInMillis
            to = start.timeInMillis + 3_600_000L
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.color(this@OccasionEditorActivity, android.R.attr.colorBackground))
        }
        val h = Ui.dp(this, 12f)
        val headerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(h, Ui.dp(this@OccasionEditorActivity, 10f), h, 0)
        }
        headerBox.addView(headerCard())
        root.addView(headerBox)
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(h, Ui.dp(this@OccasionEditorActivity, 8f), h, Ui.dp(this@OccasionEditorActivity, 8f))
        }
        scroll.addView(container)
        root.addView(scroll)
        // The save button spans the width and never scrolls: it is outside the scroll view.
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(h, Ui.dp(this@OccasionEditorActivity, 4f), h, Ui.dp(this@OccasionEditorActivity, 12f))
        }
        footer.addView(saveButton())
        root.addView(footer)
        setContentView(root)
        render()
    }

    // ---------- building blocks ----------

    private fun card(): Pair<MaterialCardView, LinearLayout> {
        val ctx = this
        val card = MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 10f) }
            radius = Ui.dp(ctx, 20f).toFloat()
            strokeWidth = Ui.dp(ctx, 1f)
            strokeColor = Ui.outline(ctx)
            setCardBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer))
            cardElevation = 0f
        }
        val inner = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 12f), Ui.dp(ctx, 14f), Ui.dp(ctx, 12f))
        }
        card.addView(inner)
        return card to inner
    }

    private fun title(text: String) = TextView(this).apply {
        this.text = text
        textSize = 13f
        typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(this@OccasionEditorActivity)
        setTextColor(Ui.primary(this@OccasionEditorActivity))
        setPadding(0, 0, 0, Ui.dp(this@OccasionEditorActivity, 8f))
    }

    private fun row(label: String, value: String, onClick: () -> Unit): LinearLayout {
        val ctx = this
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 10f))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            addView(TextView(ctx).apply {
                text = label
                textSize = 14f
                setTextColor(Ui.onSurface(ctx))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(ctx).apply {
                this.text = value
                textSize = 13f
                setTextColor(Ui.onSurfaceVariant(ctx))
                setPadding(0, 0, Ui.dp(ctx, 8f), 0)
            })
            addView(ImageView(ctx).apply {
                setImageResource(R.drawable.ic_chevron)
                imageTintList = android.content.res.ColorStateList.valueOf(Ui.onSurfaceVariant(ctx))
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 14f), Ui.dp(ctx, 14f))
            })
        }
    }

    /** A labelled switch, the same control the settings page uses. */
    private fun switchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val ctx = this
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(ctx, 4f), Ui.dp(ctx, 6f), Ui.dp(ctx, 4f), Ui.dp(ctx, 6f))
            addView(TextView(ctx).apply {
                text = label
                textSize = 15f
                setTextColor(Ui.onSurface(ctx))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            // The same switch as every other screen, in both themes: a raw MaterialSwitch drew
            // itself differently in the light theme.
            addView(Ui.neutralSwitch(ctx, checked).apply {
                setOnCheckedChangeListener { _, value -> onChange(value) }
            })
        }
    }

    private fun divider(): View {
        val ctx = this
        return View(ctx).apply {
            setBackgroundColor(Ui.outline(ctx))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 1f)
            ).apply { topMargin = Ui.dp(ctx, 2f) }
        }
    }

    private fun chip(text: String, selected: Boolean, onClick: () -> Unit) = TextView(this).apply {
        val ctx = this@OccasionEditorActivity
        this.text = text
        // Smaller than the other rows' chips: four of these share one line.
        textSize = 11f
        typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
        gravity = Gravity.CENTER
        setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 7f), Ui.dp(ctx, 6f), Ui.dp(ctx, 7f))
        isSingleLine = true
        setTextColor(if (selected) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx))
        background = Ui.rounded(Ui.chipSurface(ctx), 16f, ctx).apply {
            if (selected) setStroke(Ui.dp(ctx, 1.2f), Ui.primary(ctx))
        }
        layoutParams = LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ).apply { marginEnd = Ui.dp(ctx, 6f) }
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun chipRow(chips: List<TextView>): LinearLayout {
        val ctx = this
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            for (chip in chips) addView(chip)
        }
    }

    // ---------- the screen ----------

    private fun render() {
        container.removeAllViews()
        container.addView(nameCard())
        // One card carries the date and how it repeats, so the two can never contradict each other:
        // only the rows that apply to the choice made are shown.
        container.addView(whenCard())
        container.addView(lookCard())
    }

    private fun headerCard(): MaterialCardView {
        val ctx = this
        val back = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_chevron)
            rotation = 180f
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.onSurface(ctx))
            setPadding(Ui.dp(ctx, 4f), Ui.dp(ctx, 4f), Ui.dp(ctx, 4f), Ui.dp(ctx, 4f))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 26f), Ui.dp(ctx, 26f))
            setOnClickListener { finish() }
        }
        val trailing = ArrayList<View>()
        trailing.add(com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_play) { previewTone() })
        if (existing != null) {
            // Deleting is offered only on an occasion that exists, and it asks first.
            trailing.add(com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_delete) {
                com.abobakerahmed.rafiq.ui.Dialogs.builder(this)
                    .setTitle(R.string.occasion_delete)
                    .setMessage(R.string.occasion_delete_ask)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.occasion_delete) { _, _ ->
                        UserOccasion.delete(this, id)
                        com.abobakerahmed.rafiq.core.OccasionScheduler.arm(this)
                        finish()
                    }
                    .show()
            })
        }
        return com.abobakerahmed.rafiq.ui.Headers.build(
            ctx,
            if (existing == null) R.string.occasion_new else R.string.occasion_edit,
            R.drawable.ic_calendar,
            trailing = trailing,
            leading = back
        )
    }

    private fun nameCard(): MaterialCardView {
        val ctx = this
        val (card, inner) = card()
        val line = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        line.addView(title(getString(R.string.occasion_name) + ":").apply {
            setPadding(Ui.dp(ctx, 10f), 0, 0, 0)
        })
        line.addView(EditText(ctx).apply {
            setText(name)
            hint = getString(R.string.occasion_name_hint)
            setSingleLine()
            textSize = 15f
            setTextColor(Ui.onSurface(ctx))
            setHintTextColor(Ui.onSurfaceVariant(ctx))
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) { name = s?.toString() ?: "" }
            })
            // The field fills the rest of the row, so there is always somewhere to type.
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        inner.addView(line)
        return card
    }

    /**
     * The date and the repeat in one card. The repeat is the choice; everything under it is only
     * what that choice needs — a one-time occasion asks for no repeat date, a weekly one names its
     * weekday, and the hours appear only when the day is not an all-day one.
     */
    private fun whenCard(): MaterialCardView {
        val ctx = this
        val (card, inner) = card()
        inner.addView(title(getString(R.string.occasion_repeat)))
        inner.addView(
            chipRow(
                listOf(
                    chip(getString(R.string.occasion_once), repeat == UserOccasion.ONCE) {
                        repeat = UserOccasion.ONCE; render()
                    },
                    chip(getString(R.string.occasion_daily), repeat == UserOccasion.DAILY) {
                        repeat = UserOccasion.DAILY; render()
                    },
                    chip(getString(R.string.occasion_weekly), repeat == UserOccasion.WEEKLY) {
                        repeat = UserOccasion.WEEKLY; render()
                    },
                    chip(getString(R.string.occasion_monthly), repeat == UserOccasion.MONTHLY) {
                        repeat = UserOccasion.MONTHLY; render()
                    },
                    chip(getString(R.string.occasion_yearly), repeat == UserOccasion.YEARLY) {
                        repeat = UserOccasion.YEARLY; render()
                    }
                )
            )
        )
        // The date, named for what it does under the choice above it. A one-time occasion is one
        // day and has no range: it shows «اليوم» alone, with no «إلى».
        val startLabel = when (repeat) {
            UserOccasion.WEEKLY, UserOccasion.MONTHLY, UserOccasion.YEARLY -> getString(R.string.occasion_starts_on)
            UserOccasion.ONCE -> getString(R.string.occasion_day)
            else -> getString(R.string.occasion_from)
        }
        inner.addView(row(startLabel, dateLabel(from)) { pickDate(true) })
        // Only a repeating occasion needs to name the day it lands on; a one-time one is its date.
        when (repeat) {
            UserOccasion.WEEKLY -> {
                inner.addView(row(
                    getString(R.string.occasion_weekday),
                    Dates.weekday(Calendar.getInstance().apply { timeInMillis = from })
                ) { pickDate(true) })
            }
            UserOccasion.MONTHLY -> {
                inner.addView(row(
                    getString(R.string.occasion_month_day),
                    TimeFmt.digits(Calendar.getInstance().apply { timeInMillis = from }.get(Calendar.DAY_OF_MONTH).toString())
                ) { pickDate(true) })
            }
            UserOccasion.YEARLY -> {
                val cal = Calendar.getInstance().apply { timeInMillis = from }
                inner.addView(row(
                    getString(R.string.occasion_year_date),
                    TimeFmt.digits(cal.get(Calendar.DAY_OF_MONTH).toString()) + " " +
                        Dates.gregorianMonthName(cal.get(Calendar.MONTH))
                ) { pickDate(true) })
            }
            UserOccasion.ONCE -> Unit
            else -> {
                // Every type that spans days carries its range: every day from «من» to «إلى».
                inner.addView(row(getString(R.string.occasion_to), dateLabel(to)) { pickDate(false) })
            }
        }
        // One line, four options, a smaller font: his order, in his order of words.
        inner.addView(
            chipRow(
                listOf(
                    chip(getString(R.string.occasion_all_day), timing == 0) {
                        timing = 0; allDay = true; render()
                    },
                    chip(getString(R.string.occasion_specific), timing == 1) {
                        timing = 1; allDay = false; render()
                    },
                    chip(getString(R.string.occasion_after_prayer), timing == 3) {
                        timing = 3; allDay = false; render()
                    },
                    chip(getString(R.string.occasion_before_prayer), timing == 2) {
                        timing = 2; allDay = false; render()
                    }
                )
            )
        )
        // The hours belong to «وقت محدد» only: an all-day occasion has no time to set.
        if (timing == 1) {
            inner.addView(row(getString(R.string.occasion_time), TimeFmt.clock(minutesOf(from))) { pickTime(true) })
            inner.addView(row(getString(R.string.occasion_time_to), TimeFmt.clock(minutesOf(to))) { pickTime(false) })
        }
        // «قبل صلاة» and «بعد صلاة»: which prayer, and how far from it.
        if (timing >= 2) {
            inner.addView(row(getString(R.string.occasion_prayer), prayerLabel()) { pickPrayer() })
            inner.addView(row(getString(R.string.occasion_prayer_minutes),
                TimeFmt.digits(prayerMinutes.toString())) { pickPrayerMinutes() })
        }
        return card
    }

    /** The tone and the colour the occasion carries on the calendar. */
    private fun lookCard(): MaterialCardView {
        val ctx = this
        val (card, inner) = card()
        inner.addView(title(getString(R.string.occasion_tone)))
        inner.addView(switchRow(getString(R.string.occasion_sound_on), soundOn) { on ->
            soundOn = on
            render()
        })
        // The tone is only worth choosing when the alert is going to ring.
        if (soundOn) {
            inner.addView(row(getString(R.string.occasion_tone_pick), SoundStore.label(ctx, tone)) { pickTone() })
        }
        inner.addView(title(getString(R.string.occasion_colour)).apply {
            setPadding(0, Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 8f))
        })
        inner.addView(swatches())
        return card
    }

    /**
     * The colour list: the app's one palette, from the one source the interface palette reads, in
     * the same order and with the same circles — the automatic entry is half silver and half
     * charcoal, as it is in the interface list, and the chosen entry wears the one ring.
     *
     * What automatic resolves to has not changed: charcoal on the light theme, silver on the dark
     * one. The choice is stored as "AUTO" for that entry and as the colour's number for the rest;
     * an occasion saved before the list moved to numbers still carries its accent's name and still
     * finds its ring.
     */
    private fun swatches(): LinearLayout {
        val ctx = this
        val palette = com.abobakerahmed.rafiq.ui.Ui.accentPalette()
        val legacyAccent = com.abobakerahmed.rafiq.core.Accent.entries
            .firstOrNull { it.name.equals(colour, true) }
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            for (accent in palette) {
                val value = if (accent == null) com.abobakerahmed.rafiq.core.WidgetColours.ADAPTIVE_INV
                else com.abobakerahmed.rafiq.ui.Ui.accentThemed(ctx, accent)
                val key = if (accent == null) "AUTO" else value.toString()
                val picked = key == colour || (accent != null && legacyAccent == accent)
                addView(View(ctx).apply {
                    val size = Ui.dp(ctx, 26f)
                    layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = Ui.dp(ctx, 8f) }
                    background = com.abobakerahmed.rafiq.ui.Ui.paletteSwatch(ctx, accent, picked)
                    contentDescription = getString(
                        if (accent == null) R.string.widget_colour_auto
                        else com.abobakerahmed.rafiq.ui.Ui.accentLabelRes(ctx, accent)
                    )
                    isClickable = true
                    setOnClickListener { colour = key; render() }
                })
            }
        }
    }

    private fun saveButton(): MaterialButton {
        val ctx = this
        return MaterialButton(ctx).apply {
            setText(R.string.occasion_save)
            // The accent fill, with the ink that reads on it.
            backgroundTintList = android.content.res.ColorStateList.valueOf(Ui.primary(ctx))
            setTextColor(Ui.onAccent(ctx))
            strokeWidth = 0
            cornerRadius = Ui.dp(ctx, 24f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 50f)
            ).apply { topMargin = Ui.dp(ctx, 4f) }
            setOnClickListener { save() }
        }
    }

    private fun save() {
        if (name.isBlank()) {
            android.widget.Toast.makeText(this, R.string.occasion_name_needed, android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        var prayer: String? = null
        var offset = 0
        val start: Long
        val end: Long
        if (timing >= 2) {
            // The prayer's own minute on the day the occasion lands on, moved by the offset.
            val day = Calendar.getInstance().apply { timeInMillis = from }
            val minute = prayerMinuteOn(day, prayerKey) ?: 720
            val moved = if (timing == 2) minute - prayerMinutes else minute + prayerMinutes
            val midnight = startOfDay(from)
            start = midnight + moved * 60_000L
            // The end keeps the day he chose for it. It used to be the start plus one hour, which
            // threw the range away on any occasion that follows a prayer: «إلى» came back as «من».
            val endDay = startOfDay(to)
            val chosen = endDay + minutesOf(to) * 60_000L
            end = when {
                allDay -> endDay + 86_399_000L
                chosen > start -> chosen
                else -> start + 3_600_000L
            }
            prayer = prayerKey
            offset = if (timing == 2) -prayerMinutes else prayerMinutes
        } else {
            start = if (allDay) startOfDay(from) else from
            end = if (allDay) startOfDay(to) + 86_399_000L else to
        }
        UserOccasion.save(
            this,
            UserOccasion(id, name.trim(), allDay, start, end, repeat, tone, colour, soundOn, prayer, offset)
        )
        // It rings at its own time, on the same alarm stack the reminders use.
        com.abobakerahmed.rafiq.core.OccasionScheduler.arm(this)
        finish()
    }

    /**
     * The minute of the day the chosen target falls at, on the day the occasion is on. The derived
     * targets — الضحى، منتصف الليل الشرعي، الثلث الأخير، كل الصلوات — are worked out here the same
     * way the reminder engine works them out, so the occasion and the reminder never disagree.
     */
    private fun prayerMinuteOn(day: Calendar, key: String): Int? = runCatching {
        val prefs = com.abobakerahmed.rafiq.core.Prefs(this)
        val today = com.abobakerahmed.rafiq.core.Schedule.timesForDay(this, prefs, day) ?: return null
        val tomorrow = (day.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        fun nextFajr(): Int? =
            com.abobakerahmed.rafiq.core.Schedule.timesForDay(this, prefs, tomorrow)
                ?.get(com.abobakerahmed.rafiq.core.Prayer.FAJR)
        val maghrib = today[com.abobakerahmed.rafiq.core.Prayer.MAGHRIB]
        when {
            key.equals(com.abobakerahmed.rafiq.core.Reminders.ALL, true) ->
                com.abobakerahmed.rafiq.core.Prayer.entries.filter { it.hasAdhan }
                    .mapNotNull { today[it] }.minOrNull()
            key.equals(com.abobakerahmed.rafiq.core.Reminders.DUHA, true) ->
                today[com.abobakerahmed.rafiq.core.Prayer.SUNRISE]?.plus(15)
            key.equals(com.abobakerahmed.rafiq.core.Reminders.MIDNIGHT, true) -> {
                val fajr = nextFajr()
                if (maghrib != null && fajr != null) maghrib + (fajr + 1440 - maghrib) / 2 else null
            }
            key.equals(com.abobakerahmed.rafiq.core.Reminders.LAST_THIRD, true) -> {
                val fajr = nextFajr()
                if (maghrib != null && fajr != null) maghrib + (fajr + 1440 - maghrib) * 2 / 3 else null
            }
            else -> {
                val prayer = com.abobakerahmed.rafiq.core.Prayer.entries
                    .firstOrNull { it.name.equals(key, true) }
                    ?: com.abobakerahmed.rafiq.core.Prayer.DHUHR
                today[prayer]
            }
        }
    }.getOrNull()

    private fun prayerLabel(): String = when {
        prayerKey.equals(com.abobakerahmed.rafiq.core.Reminders.ALL, true) ->
            getString(com.abobakerahmed.rafiq.R.string.alert_target_all)
        prayerKey.equals(com.abobakerahmed.rafiq.core.Reminders.DUHA, true) ->
            getString(com.abobakerahmed.rafiq.R.string.alert_target_duha)
        prayerKey.equals(com.abobakerahmed.rafiq.core.Reminders.MIDNIGHT, true) ->
            getString(com.abobakerahmed.rafiq.R.string.midnight)
        prayerKey.equals(com.abobakerahmed.rafiq.core.Reminders.LAST_THIRD, true) ->
            getString(com.abobakerahmed.rafiq.R.string.last_third)
        else -> getString(
            com.abobakerahmed.rafiq.core.Prayer.entries
                .firstOrNull { it.name.equals(prayerKey, true) }
                ?.label ?: com.abobakerahmed.rafiq.R.string.prayer_dhuhr
        )
    }

    /** The app's one prayer picker, the same list every other screen offers. */
    private fun pickPrayer() {
        com.abobakerahmed.rafiq.ui.PrayerPick.show(
            this,
            com.abobakerahmed.rafiq.R.string.occasion_prayer,
            prayerKey
        ) { picked ->
            prayerKey = picked.lowercase()
            render()
        }
    }

    /** The one minutes dialog, with the custom entry, the same one the reminder editor opens. */
    private fun pickPrayerMinutes() {
        com.abobakerahmed.rafiq.ui.Choices.pickMinutes(
            this,
            com.abobakerahmed.rafiq.R.string.occasion_prayer_minutes,
            prayerMinutes
        ) { minutes ->
            prayerMinutes = minutes
            render()
        }
    }

    // ---------- pickers ----------

    private fun startOfDay(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun minutesOf(millis: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    private fun dateLabel(millis: Long): String =
        Dates.gregorian(Calendar.getInstance().apply { timeInMillis = millis })

    private fun pickDate(isFrom: Boolean) {
        val c = Calendar.getInstance().apply { timeInMillis = if (isFrom) from else to }
        com.abobakerahmed.rafiq.ui.Dialogs.datePicker(
            this,
            c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)
        ) { y, m, d ->
            val target = Calendar.getInstance().apply {
                timeInMillis = if (isFrom) from else to
                set(Calendar.YEAR, y); set(Calendar.MONTH, m); set(Calendar.DAY_OF_MONTH, d)
            }.timeInMillis
            if (isFrom) from = target else to = target
            if (to < from) to = from
            render()
        }
    }

    private fun pickTime(isFrom: Boolean) {
        val minutes = minutesOf(if (isFrom) from else to)
        com.abobakerahmed.rafiq.ui.Dialogs.timePicker(
            this, minutes / 60, minutes % 60, prefs.timeFormat24
        ) { h, m ->
            val target = Calendar.getInstance().apply {
                timeInMillis = if (isFrom) from else to
                set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            if (isFrom) from = target else to = target
            if (to < from) to = from
            render()
        }
    }

    private fun pickTone() {
        val options = SoundStore.options(this)
        val labels = options.map { it.label }.toTypedArray()
        val current = options.indexOfFirst { it.id == tone }.coerceAtLeast(0)
        com.abobakerahmed.rafiq.ui.Dialogs.builder(this)
            .setTitle(R.string.occasion_tone_pick)
            .setSingleChoiceItems(labels, current) { dialog, which ->
                tone = options[which].id
                dialog.dismiss()
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun previewTone() {
        com.abobakerahmed.rafiq.core.PreviewAudio.releaseAdopted()
        runCatching { preview?.release() }
        val uri = SoundStore.uri(this, SoundStore.safeId(this, tone)) ?: return
        preview = runCatching {
            android.media.MediaPlayer().apply {
                setAudioAttributes(com.abobakerahmed.rafiq.core.Notifications.attributesOf(this@OccasionEditorActivity))
                setDataSource(this@OccasionEditorActivity, uri)
                prepare()
                start()
            }
        }.getOrNull()
        // The shared layer takes this sound over, so the volume keys and «إيقاف» reach it while it
        // plays: without this a key press did nothing in the editors' previews.
        if (preview != null) {
            com.abobakerahmed.rafiq.core.PreviewAudio.adopt(this) {
                runCatching { preview?.release() }
                preview = null
            }
        }
    }

    override fun onDestroy() {
        com.abobakerahmed.rafiq.core.PreviewAudio.releaseAdopted()
        runCatching { preview?.release() }
        preview = null
        super.onDestroy()
    }
}
