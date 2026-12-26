package com.abobakerahmed.rafiq.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import com.abobakerahmed.rafiq.R
import java.util.Calendar

/**
 * The row widget: the device's width, one cell tall, the six times in one line.
 *
 * Nothing here is a stretched screenshot. The whole composition (card, corners, names, times) is
 * drawn once on a canvas at the launcher's own pixel size and density, with anti-aliasing on, so a
 * corner is a smooth arc at any radius and a digit is real text at the screen's density. The
 * launcher only gets the finished bitmap plus a click target.
 */
class RafiqWidgetRow : AppWidgetProvider() {

    companion object {
        /** Our own wake: fired at the next prayer so the row never sits on yesterday's times. */
        const val ACTION_TICK = "com.abobakerahmed.rafiq.WIDGET_ROW_TICK"

        /**
         * The click that does nothing. It exists because a RemoteViews update does not clear a
         * listener it does not set: leaving the click out kept the previous action alive, so
         * choosing «لا شيء» still opened whatever the tap did before. A real, explicit no-op
         * replaces it.
         */
        const val ACTION_NOTHING = "com.abobakerahmed.rafiq.WIDGET_ROW_NOTHING"
        private const val RC_TICK = 4207
        private const val FALLBACK_W = 320
        private const val FALLBACK_H = 56

        /** One update for every placed copy. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = runCatching {
                manager.getAppWidgetIds(ComponentName(context, RafiqWidgetRow::class.java))
            }.getOrNull() ?: return
            for (id in ids) {
                val size = sizeFor(manager, id)
                runCatching { manager.updateAppWidget(id, views(context, size.first, size.second)) }
            }
        }

        /**
         * What a tap does, as an intent both the widget and its test can read. Every action gets
         * one, including "nothing": a RemoteViews update does not clear a listener it does not
         * set, so leaving the click out kept the previous action alive. The no-op is a real
         * broadcast that does nothing, which replaces whatever was there.
         */
        fun clickIntent(context: Context, action: Int): Intent? = when (action) {
            0 -> Intent(context, RafiqWidgetRow::class.java).setAction(ACTION_NOTHING)
            2 -> Intent(context, com.abobakerahmed.rafiq.ui.MainActivity::class.java)
                .putExtra("rafiq.section", "widget")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            3 -> Intent(context, RafiqWidgetRow::class.java).setAction(ACTION_TICK)
            // An explicit intent, not the launcher's: getLaunchIntentForPackage can answer null,
            // and a null target left the widget with no click at all, which read as "stuck on
            // none" whatever he chose.
            else -> Intent(context, com.abobakerahmed.rafiq.ui.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }

        /** The launcher's real size for this copy, in dp. */
        fun sizeFor(manager: AppWidgetManager, id: Int): Pair<Int, Int> {
            val options = runCatching { manager.getAppWidgetOptions(id) }.getOrNull()
            val w = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
            val h = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) ?: 0
            val width = if (w > 0) w else FALLBACK_W
            val height = if (h > 0) h else FALLBACK_H
            return width to height
        }

        fun views(context: Context, widthDp: Int, heightDp: Int): RemoteViews {
            val prefs = Prefs(context)
            val views = RemoteViews(context.packageName, R.layout.widget_rafiq_row)
            val bitmap = runCatching { RowCanvas.bitmap(context, prefs, widthDp, heightDp) }.getOrNull()
            if (bitmap != null) {
                views.setImageViewBitmap(R.id.row_image, bitmap)
            } else {
                views.setImageViewResource(R.id.row_image, R.drawable.widget_card_charcoal_b)
            }
            // What a tap does is his choice: nothing, the app, the widget settings, or a refresh
            // that re-reads the schedule and draws the times again.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            val action = prefs.widgetTapAction
            val target = clickIntent(context, action)
                ?: Intent(context, com.abobakerahmed.rafiq.ui.MainActivity::class.java)
            val pending = target?.let {
                if (action == 3) PendingIntent.getBroadcast(context, 2, it, flags)
                else PendingIntent.getActivity(context, if (action == 2) 1 else if (action == 0) 3 else 0, it, flags)
            }
            if (pending != null) {
                views.setOnClickPendingIntent(R.id.row_root, pending)
                views.setOnClickPendingIntent(R.id.row_image, pending)
            }
            return views
        }

        /**
         * The next refresh: at the coming prayer. RTC, not RTC_WAKEUP, so it never lights the
         * screen; the row is fresh by the time anyone looks at it, and the launcher's own periodic
         * update covers the rest. One alarm at a time, replaced on every update.
         */
        fun armNext(context: Context) {
            val prefs = Prefs(context)
            val next = runCatching { Schedule.nextPrayer(context, prefs, System.currentTimeMillis()) }.getOrNull() ?: return
            val manager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, RafiqWidgetRow::class.java).setAction(ACTION_TICK)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, RC_TICK, intent, flags)
            val at = next.second + 2_000L
            runCatching {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms() ->
                        manager.setWindow(AlarmManager.RTC, at, 60_000L, pending)
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
                        manager.setExactAndAllowWhileIdle(AlarmManager.RTC, at, pending)
                    else -> manager.setExact(AlarmManager.RTC, at, pending)
                }
            }.onFailure { runCatching { manager.set(AlarmManager.RTC, at, pending) } }
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val size = sizeFor(manager, id)
            runCatching { manager.updateAppWidget(id, views(context, size.first, size.second)) }
        }
        armNext(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, newOptions: android.os.Bundle
    ) {
        val size = sizeFor(manager, id)
        runCatching { manager.updateAppWidget(id, views(context, size.first, size.second)) }
        armNext(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TICK,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED -> {
                runCatching { refresh(context) }
                armNext(context)
            }
        }
    }
}

/** The drawing itself: one flat bitmap, measured in real pixels, laid out like a CSS row. */
object RowCanvas {

    private const val PAD_X_DP = 5f
    private const val PAD_Y_DP = 3f
    private const val NAME_SHARE = 0.235f
    private const val TIME_SHARE = 0.30f

    fun bitmap(context: Context, prefs: Prefs, widthDp: Int, heightDp: Int): Bitmap {
        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val w = (widthDp * density).toInt().coerceAtLeast(64)
        val h = (heightDp * density).toInt().coerceAtLeast(40)
        // A widget bitmap travels through the launcher as a binder parcel, and that parcel gives
        // up somewhere under a megabyte: a tablet-wide row drawn 1:1 would be twice that and the
        // update would be dropped. Above the budget the same composition is drawn a little
        // smaller and the ImageView scales it back up, which at these sizes is invisible.
        val budget = 700_000
        val bytes = w.toLong() * h.toLong() * 4L
        val shrink = if (bytes > budget) kotlin.math.sqrt(budget.toDouble() / bytes.toDouble()).toFloat() else 1f
        val bitmap = Bitmap.createBitmap(
            (w * shrink).toInt().coerceAtLeast(32),
            (h * shrink).toInt().coerceAtLeast(24),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.scale(bitmap.width / w.toFloat(), bitmap.height / h.toFloat())
        val now = System.currentTimeMillis()

        // The card: his colour, his opacity, his radius, his border.
        val padX = PAD_X_DP * density
        val padY = PAD_Y_DP * density
        val card = RectF(padX, padY, w - padX, h - padY)
        if (card.width() < 8f || card.height() < 8f) return bitmap
        val radius = (card.height() / 2f) * (prefs.widgetRadiusPct.coerceIn(0, 100) / 100f)
        val dark = com.abobakerahmed.rafiq.core.ThemeManager.isDark(
            prefs,
            (context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        )
        val bg = WidgetColours.resolve(prefs.widgetBgColor, prefs.widgetAccentColour(dark), dark)
        // The setting is transparency: 0 keeps the card solid, 100 lets the wallpaper through.
        val alpha = ((100 - prefs.widgetOpacity.coerceIn(0, 100)) * 255 / 100)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bg
            setAlpha(alpha)
        }
        canvas.drawRoundRect(card, radius, radius, fill)
        val borderColour = RowInk.border(prefs, dark)
        if (prefs.widgetBorderPct > 0 && (borderColour ushr 24) != 0) {
            // Thickness is his percent of a real line: 0.4dp at 0 up to 4dp at 100.
            val thickness = (0.4f + prefs.widgetBorderPct.coerceIn(0, 100) * 0.036f) * density
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = thickness
                color = borderColour
            }
            val inset = RectF(card)
            inset.inset(stroke.strokeWidth / 2f, stroke.strokeWidth / 2f)
            canvas.drawRoundRect(inset, radius, radius, stroke)
        }

        // The six cells, laid out as equal columns inside the card's own padding.
        val times = runCatching { Schedule.timesForDay(context, prefs, Calendar.getInstance()) }.getOrNull()
        // The same rule the app's home card uses: the coming prayer, not the one in force.
        val current = runCatching { Schedule.nextPrayer(context, prefs, now) }.getOrNull()?.first
        val ink = RowInk.ink(prefs, dark)
        val accent = RowInk.accent(prefs, dark)
        val scale = (prefs.widgetTextScale.coerceIn(50, 200) / 100f)
        val innerX = 9f * density
        val left = card.left + innerX
        val right = card.right - innerX
        val colW = (right - left) / 6f
        if (colW < 12f) return bitmap

        // The widget has no font setting of its own, so it is set in the app's font like the rest.
        val face = com.abobakerahmed.rafiq.ui.Fonts.appFace(context, prefs.appFont) ?: Typeface.DEFAULT
        val nameFace = Typeface.create(face, Typeface.NORMAL)
        // Regular weight: he wants the times light, not heavy.
        val timeFace = Typeface.create(face, Typeface.NORMAL)
        val nameSize = (card.height() * NAME_SHARE).coerceAtLeast(9f * density) * scale
        val timeSize = (card.height() * TIME_SHARE).coerceAtLeast(11f * density) * scale
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = nameFace
            textSize = nameSize
            textAlign = Paint.Align.CENTER
            isSubpixelText = true
        }
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = timeFace
            textSize = timeSize
            textAlign = Paint.Align.CENTER
            isSubpixelText = true
        }

        val rtl = context.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        val order = Prayer.entries.toList().let { if (rtl) it.reversed() else it }
        val gap = 1.5f * density
        val maxText = colW * 0.94f

        for ((index, prayer) in order.withIndex()) {
            val centre = left + colW * (index + 0.5f)
            val name = Prayer.displayLabel(context, prayer)
            val minutes = times?.get(prayer)
            val time = if (minutes == null) "—" else TimeFmt.clockCompact(minutes)

            // Never let a label or a time cross into its neighbour: shrink just that word.
            fit(namePaint, name, maxText)
            fit(timePaint, time, maxText)

            val nameMetrics = namePaint.fontMetrics
            val timeMetrics = timePaint.fontMetrics
            val blockH = (nameMetrics.descent - nameMetrics.ascent) + gap + (timeMetrics.descent - timeMetrics.ascent)
            val top = card.centerY() - blockH / 2f
            val nameBaseline = top - nameMetrics.ascent
            val timeBaseline = top + (nameMetrics.descent - nameMetrics.ascent) + gap - timeMetrics.ascent

            val marked = prayer == current && prayer.hasAdhan
            namePaint.color = if (marked) accent else ink
            timePaint.color = if (marked) accent else ink
            canvas.drawText(name, centre, nameBaseline, namePaint)
            canvas.drawText(time, centre, timeBaseline, timePaint)
        }

        return bitmap
    }

    private fun fit(paint: Paint, text: String, maxWidth: Float) {
        if (paint.measureText(text) <= maxWidth) return
        var size = paint.textSize
        repeat(24) {
            size *= 0.94f
            paint.textSize = size
            if (paint.measureText(text) <= maxWidth) return
        }
    }
}

/**
 * "The same as the accent colour": the value a widget colour stores when he ties it to the accent
 * instead of picking a second hex. It can never collide with a real colour because it is not one.
 */
object WidgetColours {

    /**
     * The gold the widget paints when its accent follows the app: the app's own accent gold, read
     * from the same token every other gold element reads, in each theme.
     *
     * It was a pair of hardcoded values of its own — #D7AA77 and #2E2113 — and the second one is
     * rgb(46,33,19), which reads as black on a light card and matched neither the accent nor the
     * swatch beside it. The widget now takes the accent's colour: #D7AA77 on the dark theme and
     * #B57F3D on the light one, because that is what the accent gold resolves to there.
     */
    fun gold(context: Context, dark: Boolean): Int = androidx.core.content.ContextCompat.getColor(
        context, if (dark) R.color.gold_dark else R.color.gold
    )

    const val ACCENT = Int.MIN_VALUE

    /** Follows the theme: charcoal on a dark theme, silver on a light one. */
    const val ADAPTIVE = Int.MIN_VALUE + 1

    /** The same idea the other way round: silver on a dark theme, charcoal on a light one. */
    const val ADAPTIVE_INV = Int.MIN_VALUE + 2

    fun adaptive(dark: Boolean): Int = if (dark) 0xFF1E1E1E.toInt() else 0xFFC3CBD1.toInt()

    fun adaptiveInv(dark: Boolean): Int = if (dark) 0xFFC3CBD1.toInt() else 0xFF1E1E1E.toInt()

    fun resolve(value: Int, accent: Int, dark: Boolean = false): Int = when (value) {
        ACCENT -> accent
        ADAPTIVE -> adaptive(dark)
        ADAPTIVE_INV -> adaptiveInv(dark)
        else -> value
    }

    /**
     * His rule for the widget's accent colours: the shade he picked on the dark theme, and a deeper
     * one of the same colour on the light theme, where a pale shade would wash out. Gold is his own
     * pair, #D7AA77 and #2E2113; every other colour is deepened by the same amount.
     */
    /**
     * r98's behaviour, restored: a colour is painted exactly as he picked it. No darker shade is
     * invented for the light theme. He has now rejected that twice; it is not touched again.
     */
    @Suppress("UNUSED_PARAMETER")
    fun shade(value: Int, dark: Boolean): Int = value
}

/**
 * The ink and the accent the row writes with. His call: a colour is painted exactly as he picked
 * it, on whatever background he picked, with no lifting, no substitution and no fallback. If a
 * combination is hard to read, that is his to decide, not the app's to correct.
 */
object RowInk {

    fun luma(color: Int): Float {
        val r = (color shr 16 and 0xFF) / 255f
        val g = (color shr 8 and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    fun ink(prefs: Prefs, dark: Boolean = false): Int =
        WidgetColours.resolve(prefs.widgetTextColor, prefs.widgetAccentColour(dark), dark)

    fun accent(prefs: Prefs, dark: Boolean = false): Int =
        WidgetColours.resolve(prefs.widgetAccent, prefs.widgetAccentColour(dark), dark)

    /** His border, exactly as he picked it: no alpha is invented for it. */
    fun border(prefs: Prefs, dark: Boolean = false): Int =
        WidgetColours.resolve(prefs.widgetBorderColor, prefs.widgetAccentColour(dark), dark)
}
