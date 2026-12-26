package com.abobakerahmed.rafiq.ui.agenda

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.EditText
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Dates
import com.abobakerahmed.rafiq.core.Prayer
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.Reminder
import com.abobakerahmed.rafiq.core.ReminderScheduler
import com.abobakerahmed.rafiq.core.Reminders
import com.abobakerahmed.rafiq.core.SoundStore
import com.abobakerahmed.rafiq.core.TimeFmt
import com.abobakerahmed.rafiq.ui.BaseActivity
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Calendar

/**
 * One screen for a reminder: what it is, when it repeats, its tone, its snooze length and what the
 * volume keys do while it rings, the way an ordinary phone alarm is set up.
 */
class ReminderEditorActivity : BaseActivity() {

    companion object {
        private const val EXTRA_ID = "reminder_id"

        fun intent(context: Context, id: Long): Intent =
            Intent(context, ReminderEditorActivity::class.java).putExtra(EXTRA_ID, id)
    }

    private lateinit var prefs: Prefs
    private lateinit var container: LinearLayout
    private var existing: Reminder? = null

    private var label = ""
    private var kind = Reminders.KIND_TIME
    private var prayer = Prayer.FAJR.name
    private var offset = 60
    private var hour = 7
    private var minute = 0
    private var days = 0x7F
    private var tone = ""
    private var snooze = 10
    private var volume = Reminders.VOLUME_NOTHING
    private var customDays = false
    private var preview: android.media.MediaPlayer? = null

    /** The phone's own alarm tones, and a file from its storage, beside the app's own sounds. */
    private val pickAlarmSound = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.getParcelableExtra<android.net.Uri>(
            android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI
        )
        if (result.resultCode == RESULT_OK && uri != null) {
            tone = SoundStore.systemId(uri)
            render()
        }
    }

    private val pickToneFile = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val name = uri.lastPathSegment?.substringAfterLast('/') ?: "audio"
        Thread {
            val id = SoundStore.import(this, uri, name)
            runOnUiThread {
                if (id == null) {
                    android.widget.Toast.makeText(
                        this, getString(R.string.sound_copy_failed), android.widget.Toast.LENGTH_LONG
                    ).show()
                } else {
                    tone = id
                    render()
                }
            }
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        existing = Reminders.all(prefs).firstOrNull { it.id == intent.getLongExtra(EXTRA_ID, -1L) }
        existing?.let { r ->
            label = r.label
            kind = r.kind
            prayer = r.prayer.ifBlank { Prayer.FAJR.name }
            offset = r.offset
            hour = r.hour
            minute = r.minute
            days = r.days
            customDays = r.days != 0 && r.days != 0x7F && r.days != 0x1F
            tone = r.tone
            snooze = r.snooze
            volume = r.volume
        }
        // The header and the save button stay put; only the cards between them scroll.
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.color(this@ReminderEditorActivity, android.R.attr.colorBackground))
        }
        val h = Ui.dp(this@ReminderEditorActivity, 12f)
        val headerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(h, Ui.dp(this@ReminderEditorActivity, 10f), h, 0)
        }
        headerBox.addView(headerCard())
        root.addView(headerBox)
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(h, Ui.dp(this@ReminderEditorActivity, 8f), h, Ui.dp(this@ReminderEditorActivity, 8f))
        }
        scroll.addView(container)
        root.addView(scroll)
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(h, Ui.dp(this@ReminderEditorActivity, 4f), h, Ui.dp(this@ReminderEditorActivity, 12f))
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
        typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(this@ReminderEditorActivity)
        setTextColor(Ui.primary(this@ReminderEditorActivity))
        setPadding(0, 0, 0, Ui.dp(this@ReminderEditorActivity, 8f))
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

    private fun divider(): android.view.View {
        val ctx = this
        return android.view.View(ctx).apply {
            setBackgroundColor(Ui.outline(ctx))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 1f)
            ).apply { topMargin = Ui.dp(ctx, 2f) }
        }
    }

    private fun chip(text: String, selected: Boolean, onClick: () -> Unit) = TextView(this).apply {
        val ctx = this@ReminderEditorActivity
        this.text = text
        textSize = 12.5f
        typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
        gravity = Gravity.CENTER
        setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 7f), Ui.dp(ctx, 12f), Ui.dp(ctx, 7f))
        setTextColor(if (selected) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx))
        background = Ui.rounded(Ui.chipSurface(ctx), 16f, ctx).apply {
            if (selected) setStroke(Ui.dp(ctx, 1.2f), Ui.primary(ctx))
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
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
        container.addView(whenCard())
        container.addView(soundCard())
    }

    /**
     * The same band the other pages wear, with this screen's own controls: back, the preview of the
     * reminder's sound, and delete.
     */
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
        // The shared trailing controls, the same size and tint as on every other page.
        val trailing = ArrayList<View>()
        trailing.add(com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_play) { previewTone() })
        if (existing != null) {
            trailing.add(com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_delete) { confirmDelete() })
        }
        return com.abobakerahmed.rafiq.ui.Headers.build(
            ctx,
            if (existing == null) R.string.reminder_new else R.string.reminder_edit,
            R.drawable.ic_bell,
            trailing = trailing,
            leading = back
        )
    }

    private fun nameCard(): MaterialCardView {
        val ctx = this
        val (card, inner) = card()
        // The label and its field share one line, the label first and the field filling the rest.
        val line = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        line.addView(title(getString(R.string.reminder_label_hint) + ":").apply {
            // A measured gap after «الاسم:», about ten pixels, then the name. The label sits at the
            // right of the row, so the space that separates it from the name is its left padding.
            setPadding(Ui.dp(ctx, 10f), 0, 0, 0)
        })
        inner.addView(line)
        line.addView(EditText(ctx).apply {
            hint = getString(R.string.reminder_label_example).substringAfter(": ").substringAfter("：")
            // The name follows the label directly, and the field is only as wide as the name —
            // never stretched across the row.
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 0)
            setText(label)
            setSingleLine()
            textSize = 15f
            setTextColor(Ui.onSurface(ctx))
            setHintTextColor(Ui.onSurfaceVariant(ctx))
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {
                    label = s?.toString() ?: ""
                }
            })
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })
        return card
    }

    /**
     * The repeat and the kind in one card, the repeat first, the same order the occasion screen
     * uses: how often it comes back, then what it is, then what that choice needs.
     */
    private fun whenCard(): MaterialCardView {
        val ctx = this
        val (card, inner) = card()
        repeatInto(inner)
        inner.addView(title(getString(R.string.reminder_kind)).apply {
            setPadding(0, Ui.dp(ctx, 12f), 0, Ui.dp(ctx, 4f))
        })
        inner.addView(
            chipRow(
                listOf(
                    chip(getString(R.string.reminder_kind_time), kind == Reminders.KIND_TIME) {
                        kind = Reminders.KIND_TIME
                        render()
                    },
                    chip(getString(R.string.reminder_kind_before), kind == Reminders.KIND_BEFORE) {
                        kind = Reminders.KIND_BEFORE
                        render()
                    },
                    chip(getString(R.string.reminder_kind_after), kind == Reminders.KIND_AFTER) {
                        kind = Reminders.KIND_AFTER
                        render()
                    }
                )
            )
        )
        if (kind == Reminders.KIND_TIME) {
            inner.addView(row(getString(R.string.reminder_time), TimeFmt.clock(hour * 60 + minute)) { pickTime() })
        } else {
            inner.addView(row(getString(R.string.reminder_pick_prayer), targetLabel(prayer)) { pickPrayer() })
            inner.addView(
                row(
                    getString(R.string.reminder_offset),
                    getString(R.string.reminder_minutes, TimeFmt.digits(offset.toString()))
                ) { pickOffset() }
            )
        }
        return card
    }

    private fun repeatInto(inner: LinearLayout) {
        val ctx = this
        inner.addView(title(getString(R.string.reminder_repeat)))
        val custom = customDays
        inner.addView(
            chipRow(
                listOf(
                    chip(getString(R.string.repeat_once), days == 0 && !customDays) {
                        days = 0
                        customDays = false
                        render()
                    },
                    chip(getString(R.string.repeat_daily), days == 0x7F && !customDays) {
                        days = 0x7F
                        customDays = false
                        render()
                    },
                    chip(getString(R.string.repeat_custom), customDays) {
                        customDays = true
                        if (days == 0) days = 0x1F
                        render()
                    }
                )
            )
        )
        if (custom) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, Ui.dp(ctx, 10f), 0, 0)
            }
            for (i in 0..6) {
                // Saturday first, as every week in the app is drawn. The bit is still Monday-based.
                val bit = (i + 5) % 7
                val on = days and (1 shl bit) != 0
                row.addView(TextView(ctx).apply {
                    // The full name, not an abbreviation: he wants السبت الأحد الاثنين on one line,
                    // so the padding comes down and the text shrinks to fit rather than being cut.
                    text = Dates.weekdayShort(bit)
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 9.5f)
                    maxLines = 1
                    isSingleLine = true
                    includeFontPadding = false
                    gravity = Gravity.CENTER
                    typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
                    setTextColor(if (on) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx))
                    background = Ui.rounded(Ui.chipSurface(ctx), 12f, ctx).apply {
                        if (on) setStroke(Ui.dp(ctx, 1.2f), Ui.primary(ctx))
                    }
                    setPadding(Ui.dp(ctx, 1f), Ui.dp(ctx, 8f), Ui.dp(ctx, 1f), Ui.dp(ctx, 8f))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = Ui.dp(ctx, 2f)
                    }
                    setOnClickListener {
                        days = if (on) days and (1 shl bit).inv() else days or (1 shl bit)
                        customDays = true
                        render()
                    }
                })
            }
            inner.addView(row)
        }
    }

    private fun soundCard(): MaterialCardView {
        val ctx = this
        val (card, inner) = card()
        inner.addView(title(getString(R.string.reminder_tone)))
        inner.addView(row(getString(R.string.reminder_tone_pick), SoundStore.label(ctx, toneId())) { pickTone() })
        inner.addView(
            row(
                getString(R.string.reminder_snooze_len),
                getString(R.string.reminder_minutes, TimeFmt.digits(snooze.toString()))
            ) { pickSnooze() }
        )
        inner.addView(row(getString(R.string.reminder_volume_keys), volumeLabel()) { pickVolume() })
        return card
    }

    /** The save action: the accent on the border and the word, never as a fill. */
    /** A quiet outlined button: the accent on the border and the word, never as a fill. */
    private fun previewButton(label: String, onClick: () -> Unit): View {
        val ctx = this
        return TextView(ctx).apply {
            text = "\u25B6  " + label
            textSize = 12.5f
            gravity = Gravity.CENTER
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.primary(ctx))
            background = Ui.rounded(Ui.chipSurface(ctx), 18f, ctx).apply {
                setStroke(Ui.dp(ctx, 1.2f), Ui.primary(ctx))
            }
            setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 9f), Ui.dp(ctx, 14f), Ui.dp(ctx, 9f))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 10f) }
            isClickable = true
            setOnClickListener { onClick() }
        }
    }

    /** Plays the reminder's tone once, so the preview is the real sound. */
    private fun previewTone() {
        com.abobakerahmed.rafiq.core.PreviewAudio.releaseAdopted()
        runCatching { preview?.release() }
        val uri = SoundStore.uri(this, SoundStore.safeId(this, toneId())) ?: return
        preview = runCatching {
            android.media.MediaPlayer().apply {
                // The preview is heard on the alert type he chose, like the real reminder.
                setAudioAttributes(
                    com.abobakerahmed.rafiq.core.Notifications.attributesOf(this@ReminderEditorActivity)
                )
                setDataSource(this@ReminderEditorActivity, uri)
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

    private fun saveButton(): MaterialButton {
        val ctx = this
        return MaterialButton(ctx).apply {
            setText(R.string.reminder_save)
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

    // ---------- pickers ----------

    private fun pickTime() {
        com.abobakerahmed.rafiq.ui.Dialogs.timePicker(this, hour, minute, prefs.timeFormat24) { h, m ->
            hour = h
            minute = m
            render()
        }
    }

    /** The app's one prayer picker, with the last third this screen also offers. */
    private fun pickPrayer() {
        com.abobakerahmed.rafiq.ui.PrayerPick.show(this, R.string.reminder_pick_prayer, prayer) { picked ->
            prayer = picked
            render()
        }
    }

    /** The one minutes dialog, with the custom entry. */
    private fun pickOffset() {
        com.abobakerahmed.rafiq.ui.Choices.pickMinutes(this, R.string.reminder_offset, offset) { minutes ->
            offset = minutes
            render()
        }
    }

    private fun pickTone() {
        val options = SoundStore.options(this)
        // Two rows above the app's own sounds: the phone's alarm tones, and a file of his own.
        val labels = (
            listOf(getString(R.string.sound_system_alarm), getString(R.string.sound_pick_file)) +
                options.map { it.label }
            ).toTypedArray()
        val current = options.indexOfFirst { it.id == toneId() }
        val selected = if (current >= 0) current + 2 else 0
        com.abobakerahmed.rafiq.ui.Dialogs.builder(this)
            .setTitle(R.string.reminder_tone_pick)
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                dialog.dismiss()
                when {
                    which == 0 -> {
                        val intent = android.content.Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(
                                android.media.RingtoneManager.EXTRA_RINGTONE_TYPE,
                                android.media.RingtoneManager.TYPE_ALARM
                            )
                            putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            putExtra(
                                android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                SoundStore.uri(this@ReminderEditorActivity, toneId())
                            )
                        }
                        pickAlarmSound.launch(intent)
                    }
                    which == 1 -> pickToneFile.launch(arrayOf("*/*"))
                    else -> {
                        tone = options[which - 2].id
                        render()
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickSnooze() {
        val values = listOf(5, 10, 15, 20, 30)
        val labels = values.map { getString(R.string.reminder_minutes, TimeFmt.digits(it.toString())) }.toTypedArray()
        com.abobakerahmed.rafiq.ui.Dialogs.builder(this)
            .setTitle(R.string.reminder_snooze_len)
            .setSingleChoiceItems(labels, values.indexOf(snooze).coerceAtLeast(0)) { dialog, which ->
                snooze = values[which]
                dialog.dismiss()
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickVolume() {
        // The four he named, in his order, from the one list the settings page also offers.
        val values = com.abobakerahmed.rafiq.ui.Choices.VOLUME_ACTIONS
        val labels = com.abobakerahmed.rafiq.ui.Choices.volumeLabels(this)
        com.abobakerahmed.rafiq.ui.Dialogs.builder(this)
            .setTitle(R.string.reminder_volume_keys)
            .setSingleChoiceItems(labels, values.indexOf(volume).coerceAtLeast(0)) { dialog, which ->
                volume = values[which]
                dialog.dismiss()
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun volumeLabel(): String = com.abobakerahmed.rafiq.ui.Choices.volumeLabel(this, volume)

    private fun targetLabel(name: String): String = when {
        name == Reminders.LAST_THIRD -> getString(R.string.last_third)
        name == Reminders.MIDNIGHT -> getString(R.string.midnight)
        name == Reminders.DUHA -> getString(R.string.alert_target_duha)
        name.equals(Reminders.ALL, true) -> getString(R.string.alert_target_all)
        else -> Prayer.entries.firstOrNull { it.name.equals(name, true) }
            ?.let { getString(it.label) } ?: getString(R.string.prayer_fajr)
    }

    private fun toneId(): String = tone.ifBlank { prefs.soundGeneral }

    // ---------- save and delete ----------

    private fun save() {
        val now = System.currentTimeMillis()
        val id = existing?.id ?: Reminders.newId()
        val next = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
        }
        val prayerRelative = kind != Reminders.KIND_TIME
        val updated = Reminder(
            id = id,
            hour = hour,
            minute = minute,
            label = label.trim(),
            days = days,
            at = if (days == 0 && !prayerRelative) next.timeInMillis else 0L,
            enabled = true,
            kind = kind,
            prayer = if (prayerRelative) prayer else "",
            offset = if (prayerRelative) offset else 0,
            tone = tone,
            suhoor = existing?.suhoor ?: false,
            snooze = snooze,
            volume = volume
        )
        Reminders.upsert(prefs, updated)
        ReminderScheduler.arm(this)
        finish()
    }

    private fun confirmDelete() {
        val reminder = existing ?: return
        com.abobakerahmed.rafiq.ui.Dialogs.builder(this)
            .setTitle(R.string.reminder_delete_confirm)
            .setPositiveButton(R.string.reminder_delete) { _, _ ->
                Reminders.remove(prefs, reminder.id)
                ReminderScheduler.arm(this)
                finish()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
