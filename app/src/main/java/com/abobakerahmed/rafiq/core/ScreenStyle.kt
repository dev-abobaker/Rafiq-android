package com.abobakerahmed.rafiq.core

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.ui.Fonts
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.button.MaterialButton
import java.io.File
import java.io.FileOutputStream

/**
 * The look of the two full-screen screens, the adhan and the alarm: the background (pure black or
 * a photo from the phone), whether that background is solid or see-through, the face, the colour
 * of the text, where the block sits, and the shape of the buttons. Nothing here touches the
 * full-screen-over-the-lock-screen behaviour: stop and snooze stay where they are.
 */
object ScreenStyle {
    /**
     * A colour code he typed, as one number. Accepted: #AARRGGBB (eight digits, the form he wrote),
     * #RRGGBB (six), and the short #ARGB / #RGB forms, with or without the hash. Anything else
     * returns null so the caller can tell him instead of guessing.
     */
    fun parseColor(text: String): Int? {
        val raw = text.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
        if (raw.isEmpty() || raw.length !in intArrayOf(3, 4, 6, 8)) return null
        if (!raw.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        // Long, not Int: eight digits starting with FF do not fit an Int and threw.
        fun hex(part: String) = part.toLong(16)
        val value: Long = when (raw.length) {
            3 -> {
                // #RGB: every digit doubles, and the colour is opaque.
                val r = hex(raw[0].toString() + raw[0])
                val g = hex(raw[1].toString() + raw[1])
                val b = hex(raw[2].toString() + raw[2])
                (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
            }
            4 -> {
                // #ARGB
                val a = hex(raw[0].toString() + raw[0])
                val r = hex(raw[1].toString() + raw[1])
                val g = hex(raw[2].toString() + raw[2])
                val b = hex(raw[3].toString() + raw[3])
                (a.toLong() shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
            }
            6 -> (0xFFL shl 24) or hex(raw)
            else -> hex(raw)
        }
        return value.toInt()
    }


    /** The adhan screen and the alarm screen keep their own look. */
    const val SCOPE_ADHAN = "adhan"
    const val SCOPE_ALARM = "alarm"
    // The dua after the adhan is its own full screen, with its own card and its own look.
    const val SCOPE_DUA = "dua"

    const val BG_BLACK = 0
    const val BG_PHOTO = 1
    const val BG_WHITE = 2
    const val BG_COLOR = 3

    const val LAYOUT_CENTER = 0
    const val LAYOUT_BOTTOM = 1
    const val LAYOUT_TOP = 2

    const val SHAPE_PILL = 0
    const val SHAPE_ROUNDED = 1

    private const val DIR = "screen"
    private const val FILE = "background.jpg"

    /** What the two screens hand over so one style can dress both. */
    class Targets(
        val root: View,
        val scrim: View,
        val column: LinearLayout,
        val panel: LinearLayout,
        val title: TextView,
        val subtitle: TextView,
        val muted: TextView?,
        val buttons: List<MaterialButton>
    )

    fun photoFile(context: Context, scope: String = SCOPE_ADHAN): File =
        File(File(context.filesDir, DIR), scope + "-" + FILE)

    fun hasPhoto(context: Context, scope: String = SCOPE_ADHAN): Boolean = photoFile(context, scope).exists()

    /** Copies the picked picture into app storage, scaled down so the screen opens fast. */
    fun importPhoto(context: Context, uri: Uri, scope: String = SCOPE_ADHAN): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1600 && bounds.outHeight / (sample * 2) >= 1600) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = runCatching {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        }.getOrNull() ?: return false
        val file = photoFile(context, scope)
        file.parentFile?.mkdirs()
        return runCatching {
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            true
        }.getOrDefault(false)
    }

    fun clearPhoto(context: Context, scope: String = SCOPE_ADHAN) {
        photoFile(context, scope).delete()
    }

    /** True when a colour is light enough that dark ink is needed on top of it. */
    fun isPale(color: Int): Boolean {
        val luma = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)
        return luma > 160
    }

    /** The accent pushed toward black, so it still reads as the same colour on a light background. */
    private fun deepAccent(color: Int): Int = Color.rgb(
        (Color.red(color) * 0.45f).toInt(),
        (Color.green(color) * 0.45f).toInt(),
        (Color.blue(color) * 0.45f).toInt()
    )

    /**
     * The colours a full-screen accent can be: the app's own palette with its real names, then
     * white and black. Every colour list in the app offers these, so they cannot disagree.
     */
    fun accentChoices(context: Context): List<Pair<Int, Int>> {
        // His list, exactly: the automatic entry first, then the seven accents in the order he
        // gave, and nothing he did not name. Read from the one palette in Ui, so the app's colour
        // list, the occasion's colour list and this cannot disagree.
        return com.abobakerahmed.rafiq.ui.Ui.accentPalette().map { accent ->
            if (accent == null) {
                com.abobakerahmed.rafiq.R.string.widget_colour_auto to
                    com.abobakerahmed.rafiq.core.WidgetColours.ADAPTIVE_INV
            } else {
                com.abobakerahmed.rafiq.ui.Ui.accentLabelRes(context, accent) to
                    com.abobakerahmed.rafiq.ui.Ui.accentThemed(context, accent)
            }
        }
    }

    /** The accent the automatic entry stands for: charcoal in light, silver in dark. */
    fun automaticAccent(): Accent = Accent.NEUTRAL

    /** The theme in force, read the way the rest of the app reads it. */
    fun dark(context: Context): Boolean = com.abobakerahmed.rafiq.core.ThemeManager.isDark(
        Prefs(context),
        (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    )

    /** Any stored accent, including the automatic entry, as a colour the screen can paint. */
    fun accentOf(context: Context, stored: Int): Int =
        if (stored == com.abobakerahmed.rafiq.core.WidgetColours.ADAPTIVE_INV)
            com.abobakerahmed.rafiq.core.WidgetColours.adaptiveInv(dark(context))
        else accentOf(stored)

    /** An occasion's colour, stored as a name, a number or the automatic entry. */
    fun occasionColour(context: Context, stored: String): Int {
        if (stored.isBlank()) return com.abobakerahmed.rafiq.ui.Ui.accentToken(context, Accent.GOLD)
        if (stored == "AUTO") return com.abobakerahmed.rafiq.core.WidgetColours.adaptiveInv(dark(context))
        stored.toIntOrNull()?.let { value -> return accentOf(context, value) }
        val accent = runCatching { Accent.valueOf(stored) }.getOrNull() ?: Accent.GOLD
        return com.abobakerahmed.rafiq.ui.Ui.accentToken(context, accent)
    }

    /**
     * The stored accent as a colour. The first five numbers are the old fixed palette and still
     * resolve to what they always did, so a screen styled before this change keeps its colour.
     */
    fun accentOf(stored: Int): Int = if (stored in 0..4) accentColor(stored) else stored

    fun accentColor(index: Int): Int = when (index) {
        1 -> 0xFFE8C89A.toInt()
        2 -> 0xFF57D3A8.toInt()
        3 -> 0xFF8FB8E8.toInt()
        4 -> 0xFFC3CBD1.toInt()
        else -> 0xFFFFFFFF.toInt()
    }

    /** The theme the activity should set before its window exists. */
    fun theme(context: Context, scope: String = SCOPE_ADHAN): Int {
        val prefs = Prefs(context)
        val clear = prefs.screenBool(scope, KEY_CLEAR, false) && prefs.screenBool(scope, KEY_EFFECTS, true)
        return if (clear) R.style.Theme_Rafiq_Adhan_Clear else R.style.Theme_Rafiq_Adhan
    }

    // The stored keys of one scope.
    const val KEY_BACKGROUND = "background"
    const val KEY_CLEAR = "clear"
    /** Whether the full screen opens at all for this scope. */
    const val KEY_ENABLED = "enabled"
    const val KEY_FONT = "font"
    const val KEY_ACCENT = "accent"
    const val KEY_LAYOUT = "layout"
    const val KEY_SHAPE = "shape"
    const val KEY_COLOR = "bg_color"
    const val KEY_OPACITY = "opacity"
    const val KEY_BLUR = "blur"
    // Whether the transparency group is on at all, and whether a card sits behind the text.
    const val KEY_EFFECTS = "effects"
    const val KEY_PANEL = "panel"

    fun decorate(activity: AppCompatActivity, targets: Targets, scope: String = SCOPE_ADHAN) {
        val prefs = Prefs(activity)
        val accent = accentOf(activity, prefs.screenInt(scope, KEY_ACCENT, 0))
        val clear = prefs.screenBool(scope, KEY_CLEAR, false)
        // The percentage is how much shows through, so a higher number is a clearer screen.
        val opacity = prefs.screenInt(scope, KEY_OPACITY, 20).coerceIn(0, 100)
        val blur = prefs.screenInt(scope, KEY_BLUR, 0).coerceIn(0, 100)
        val background = prefs.screenInt(scope, KEY_BACKGROUND, BG_BLACK)
        val photo = if (background == BG_PHOTO) {
            photoFile(activity, scope).takeIf { it.exists() }
        } else null
        val bitmap: Bitmap? = photo?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull() }
        if (bitmap != null) {
            val shown = if (blur > 0) Blur.of(bitmap, blur) else bitmap
            targets.root.background = BitmapDrawable(activity.resources, shown).apply {
                alpha = if (clear) (100 - opacity) * 255 / 100 else 255
            }
            // A light overall darkening, then a panel in the user's colour behind the text and the
            // buttons, so the name and the time stay readable over a bright photo as well as a dark
            // one. The panel fades in from the top so the picture still shows.
            targets.scrim.visibility = View.VISIBLE
            targets.scrim.setBackgroundColor(
                Color.argb(if (clear) 0x1A else 0x59, 0, 0, 0)
            )
            val deep = Color.rgb(
                (Color.red(accent) * 0.18f).toInt(),
                (Color.green(accent) * 0.18f).toInt(),
                (Color.blue(accent) * 0.18f).toInt()
            )
            val gradient = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.argb(0x66, Color.red(deep), Color.green(deep), Color.blue(deep)),
                    Color.argb(0xF5, Color.red(deep), Color.green(deep), Color.blue(deep))
                )
            )
            // The card behind the text and the buttons is his choice now, not a fixture.
            if (prefs.screenBool(scope, KEY_PANEL, true)) {
                gradient.cornerRadius = Ui.dp(activity, 28f).toFloat()
                targets.panel.background = gradient
                targets.panel.setPadding(
                    Ui.dp(activity, 10f), Ui.dp(activity, 18f), Ui.dp(activity, 10f), Ui.dp(activity, 18f)
                )
            } else {
                targets.panel.background = null
                targets.panel.setPadding(0, 0, 0, 0)
            }
        } else {
            val solid = when (background) {
                BG_WHITE -> Color.WHITE
                BG_COLOR -> prefs.screenInt(scope, KEY_COLOR, 0xFF101010.toInt())
                else -> Color.BLACK
            }
            // The percentage is how much shows through: 0 is a solid screen, 100 is the app behind.
            // The same arithmetic for every flat colour, so black and white behave identically.
            val alpha = if (clear) (100 - opacity) * 255 / 100 else 255
            // On a flat colour there is no picture to soften, so the blur goes to the window behind
            // the screen, which is what the eye reads as blurred anyway (Android 12 and up).
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                runCatching {
                    activity.window.setBackgroundBlurRadius(
                        if (clear && blur > 0) Ui.dp(activity, 4f + blur * 0.3f) else 0
                    )
                }
            }
            targets.root.setBackgroundColor(Color.argb(alpha, Color.red(solid), Color.green(solid), Color.blue(solid)))
            targets.scrim.visibility = View.GONE
            targets.panel.background = null
            targets.panel.setPadding(0, 0, 0, 0)
        }

        // On a white or pale background the accent alone would disappear, so it is deepened to ink.
        val lightBackground = if (photo != null) false else when (background) {
            BG_WHITE -> true
            BG_COLOR -> isPale(prefs.screenInt(scope, KEY_COLOR, 0xFF101010.toInt()))
            else -> false
        }
        val ink = if (lightBackground) deepAccent(accent) else accent

        val face = Fonts.appFace(activity, prefs.screenInt(scope, KEY_FONT, 2))
        if (face != null) {
            targets.title.typeface = face
            targets.subtitle.typeface = face
        }
        targets.title.setTextColor(ink)
        targets.subtitle.setTextColor(Ui.withAlpha(ink, 200))
        targets.muted?.setTextColor(Ui.withAlpha(ink, 150))

        when (prefs.screenInt(scope, KEY_LAYOUT, LAYOUT_CENTER)) {
            LAYOUT_BOTTOM -> {
                targets.column.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                targets.column.setPadding(
                    Ui.dp(activity, 24f), Ui.dp(activity, 24f), Ui.dp(activity, 24f), Ui.dp(activity, 56f)
                )
            }
            LAYOUT_TOP -> {
                targets.column.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                targets.column.setPadding(
                    Ui.dp(activity, 24f), Ui.dp(activity, 56f), Ui.dp(activity, 24f), Ui.dp(activity, 24f)
                )
            }
            else -> {
                targets.column.gravity = Gravity.CENTER
                targets.column.setPadding(
                    Ui.dp(activity, 24f), Ui.dp(activity, 24f), Ui.dp(activity, 24f), Ui.dp(activity, 24f)
                )
            }
        }

        val radius = if (prefs.screenInt(scope, KEY_SHAPE, SHAPE_PILL) == SHAPE_ROUNDED) {
            Ui.dp(activity, 14f)
        } else {
            Ui.dp(activity, 27f)
        }
        for (button in targets.buttons) {
            button.cornerRadius = radius
            if (button.tag != "primary") button.setTextColor(accent)
        }
    }
}
