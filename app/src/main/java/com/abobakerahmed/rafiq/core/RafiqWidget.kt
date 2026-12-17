package com.abobakerahmed.rafiq.core

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Intent
import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.widget.RemoteViews
import com.abobakerahmed.rafiq.R
import java.util.Calendar

/**
 * The home-screen widgets. Two shapes: five prayers in one row, and the fuller card with the
 * countdown, the clock, both dates, the place, a progress bar and the prayer times.
 *
 * Both read the app's own prayer settings and keep their own look: colours, transparency, border,
 * face, text size, which elements show, and how often they redraw.
 */
/** Style (b): device width by two, date line, next prayer with a live countdown, then the six. */
class RafiqWidgetWide : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val (w, h) = WidgetRender.sizeFor(manager, id, 320, 140)
            manager.updateAppWidget(id, WidgetRender.wide(context, w, h))
        }
    }
    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, newOptions: android.os.Bundle
    ) {
        val w = newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320)
        val h = newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140)
        manager.updateAppWidget(id, WidgetRender.wide(context, w, h))
    }
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) WidgetRender.refresh(context)
    }
}

/** Style (c): a square card with the shrinking ring around the next prayer. */
class RafiqWidgetRing : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val (w, h) = WidgetRender.sizeFor(manager, id, 140, 140)
            manager.updateAppWidget(id, WidgetRender.ring(context, w, h))
        }
    }
    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, newOptions: android.os.Bundle
    ) {
        val w = newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 140)
        val h = newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140)
        manager.updateAppWidget(id, WidgetRender.ring(context, w, h))
    }
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) WidgetRender.refresh(context)
    }
}

/** Style (d): device width by one, two lines of text. */
class RafiqWidgetLines : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val (w, h) = WidgetRender.sizeFor(manager, id, 320, 60)
            manager.updateAppWidget(id, WidgetRender.lines(context, w, h))
        }
    }
    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, newOptions: android.os.Bundle
    ) {
        val w = newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320)
        val h = newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 60)
        manager.updateAppWidget(id, WidgetRender.lines(context, w, h))
    }
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) WidgetRender.refresh(context)
    }
}

object WidgetRender {

    /**
     * Builds the widget and never throws: if the full layout cannot be built on this device the
     * widget still shows the next prayer as plain text instead of coming up blank.
     */
    fun safe(context: Context, large: Boolean): RemoteViews = try {
        // Every step inside is guarded on its own, so this only catches a failure to build the
        // RemoteViews at all, which would otherwise leave the widget with nothing.
        if (large) large(context) else small(context)
    } catch (t: Throwable) {
        fallback(context, t)
    }

    private fun fallback(context: Context, t: Throwable): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_fallback)
        val prefs = Prefs(context)
        val now = System.currentTimeMillis()
        val next = Schedule.nextPrayer(context, prefs, now)
        val label = next?.let { context.getString(it.first.label) } ?: ""
        val at = next?.let { clock(TimeFmt.minutesInZone(prefs, it.second)) } ?: ""
        val text = context.getString(R.string.app_name) + "  " + label + "  " + at + "\n" +
            clock(TimeFmt.minutesInZone(prefs, now))
        views.setTextViewText(R.id.widget_fallback_text, text)
        android.util.Log.w("RafiqWidget", "widget layout failed", t)
        return views
    }

    /** The five prayers the small widget carries, and the six the large one shows. */
    private val smallOrder = listOf(
        Prayer.FAJR to R.string.prayer_fajr,
        Prayer.DHUHR to R.string.prayer_dhuhr,
        Prayer.ASR to R.string.prayer_asr,
        Prayer.MAGHRIB to R.string.prayer_maghrib,
        Prayer.ISHA to R.string.prayer_isha
    )

    private val largeOrder = listOf(
        Prayer.FAJR to R.string.prayer_fajr,
        Prayer.SUNRISE to R.string.prayer_sunrise,
        Prayer.DHUHR to R.string.prayer_dhuhr,
        Prayer.ASR to R.string.prayer_asr,
        Prayer.MAGHRIB to R.string.prayer_maghrib,
        Prayer.ISHA to R.string.prayer_isha
    )

    /** The size the launcher has actually given this widget, in dp. */
    fun sizeFor(manager: AppWidgetManager?, id: Int, defaultWidth: Int, defaultHeight: Int): Pair<Int, Int> {
        val options = runCatching { manager?.getAppWidgetOptions(id) }.getOrNull()
            ?: return defaultWidth to defaultHeight
        val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        return (if (w > 0) w else defaultWidth) to (if (h > 0) h else defaultHeight)
    }

    /** How much to grow or shrink the text for the width the widget actually has. */
    private fun textScale(prefs: Prefs, widthDp: Int, baseWidth: Int): Float =
        (widthDp.toFloat() / baseWidth.toFloat()).coerceIn(0.7f, 1.6f) *
            (prefs.widgetTextScale.coerceIn(50, 200) / 100f)

    private fun setSizes(views: RemoteViews, ids: IntArray, base: Float, scale: Float) {
        for (id in ids) {
            views.setTextViewTextSize(id, android.util.TypedValue.COMPLEX_UNIT_SP, base * scale)
        }
    }

    /** The card behind every style: his colour, his corner radius, his opacity, his border. */
    fun cardBitmap(context: Context, prefs: Prefs): android.graphics.Bitmap {
        // Drawn small and stretched by the ImageView: the card is one flat colour with rounded
        // corners, so a 120x60 bitmap looks the same as a screen-sized one and costs about 29 KB
        // instead of 2.3 MB. The radius is drawn to the same proportion of the width, so the
        // corners still come out at the dp value he set.
        // Drawn finer than before: at 120x60 the launcher stretched the corner arcs eight times
        // over and they came out as stairs. 480x240 in 565 keeps the same few hundred kilobytes
        // while the corners arrive nearly smooth; the transparency is applied to the view instead
        // of to the pixels, which is what lets 565 do here.
        val w = 480
        val h = 240
        val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.RGB_565)
        val canvas = android.graphics.Canvas(bitmap)
        val radius = (h / 2f) * (prefs.widgetRadiusPct.coerceIn(0, 100) / 100f)
        val rect = android.graphics.RectF(0f, 0f, w.toFloat(), h.toFloat())
        val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        fill.color = prefs.widgetBgColor
        fill.alpha = 255
        canvas.drawRoundRect(rect, radius, radius, fill)
        if (prefs.widgetBorder) {
            val stroke = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            stroke.style = android.graphics.Paint.Style.STROKE
            stroke.strokeWidth = (prefs.widgetBorderPct.coerceIn(0, 100) / 100f) * 2f
            stroke.color = 0x33FFFFFF
            val inset = android.graphics.RectF(0.5f, 0.5f, w - 0.5f, h - 0.5f)
            canvas.drawRoundRect(inset, radius, radius, stroke)
        }
        return bitmap
    }

    /** The ring of style (c): how much of the interval to the next prayer is left. */
    fun ringBitmap(
        context: Context, percent: Int, colour: Int, sizeDp: Int = 112
    ): android.graphics.Bitmap {
        val density = context.resources.displayMetrics.density
        val size = (sizeDp * density).toInt().coerceAtLeast(8)
        val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val stroke = 7f * density
        val pad = stroke / 2 + density
        val rect = android.graphics.RectF(pad, pad, size - pad, size - pad)
        val track = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = stroke
            this.color = 0x33FFFFFF
        }
        canvas.drawArc(rect, 0f, 360f, false, track)
        val arc = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = android.graphics.Paint.Cap.ROUND
            this.color = colour
        }
        canvas.drawArc(rect, -90f, 360f * (percent.coerceIn(0, 100) / 100f), false, arc)
        return bitmap
    }

    /** «الأربعاء - 16 ديسمبر 2026 | 7 رجب 1448 هـ» — the weekday is the real one for the date. */
    private fun dateLine(context: Context, prefs: Prefs): String {
        val cal = Calendar.getInstance()
        val weekday = Dates.weekday(cal)
        val greg = Dates.gregorianDayMonthYear(cal)
        val hijri = Dates.hijri(cal, prefs.hijriOffset)
        return weekday + " - " + greg + " | " + hijri
    }

    /**
     * A countdown that ticks itself on the launcher: no alarms, no wake-ups. A Chronometer counts
     * from a base on the device's elapsed clock, so the wall-clock target becomes
     * elapsedRealtime plus the time left; handing it a wall-clock instant makes it count down
     * from a hundred thousand hours.
     */
    private fun chronometer(views: RemoteViews, id: Int, target: Long?) {
        if (target == null) return
        val remaining = (target - System.currentTimeMillis()).coerceAtLeast(0L)
        val base = android.os.SystemClock.elapsedRealtime() + remaining
        views.setChronometer(id, base, "%s", true)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            views.setChronometerCountDown(id, true)
        }
    }

    /** Style (b): his four lines, with the prayer that is now marked in the accent colour. */
    fun wide(context: Context, widthDp: Int = 320, heightDp: Int = 140): RemoteViews {
        val prefs = Prefs(context)
        val views = RemoteViews(context.packageName, R.layout.widget_rafiq_wide)
        val now = System.currentTimeMillis()
        val scale = textScale(prefs, widthDp, 320)
        val next = runCatching { Schedule.nextPrayer(context, prefs, now) }.getOrNull()
        val current = runCatching { Schedule.previousPrayer(context, prefs, now) }.getOrNull()?.first
        val accent = prefs.widgetAccent
        val ink = prefs.widgetTextColor
        guard(context) {
            views.setImageViewBitmap(R.id.wide_card, cardBitmap(context, prefs))
            views.setFloat(R.id.wide_card, "setAlpha", prefs.widgetOpacity.coerceIn(0, 100) / 100f)
            views.setTextViewText(R.id.wide_next_label, context.getString(R.string.widget_next_label))
            views.setTextColor(R.id.wide_next_label, ink)
            views.setTextViewText(R.id.wide_next_name, context.getString(next?.first?.label ?: R.string.app_name))
            views.setTextColor(R.id.wide_next_name, accent)
            views.setTextViewText(R.id.wide_after, context.getString(R.string.widget_after))
            views.setTextColor(R.id.wide_after, ink)
            views.setTextColor(R.id.wide_next_countdown, accent)
            views.setTextViewTextSize(R.id.wide_next_label, android.util.TypedValue.COMPLEX_UNIT_SP, 13f * scale)
            views.setTextViewTextSize(R.id.wide_next_name, android.util.TypedValue.COMPLEX_UNIT_SP, 15f * scale)
            views.setTextViewTextSize(R.id.wide_after, android.util.TypedValue.COMPLEX_UNIT_SP, 13f * scale)
            views.setTextViewTextSize(R.id.wide_next_countdown, android.util.TypedValue.COMPLEX_UNIT_SP, 15f * scale)
            views.setTextViewText(R.id.wide_date, dateLine(context, prefs))
            views.setTextColor(R.id.wide_date, ink)
            views.setTextViewTextSize(R.id.wide_date, android.util.TypedValue.COMPLEX_UNIT_SP, 11f * scale)
        }
        guard(context) { chronometer(views, R.id.wide_next_countdown, next?.second) }
        val nameIds = intArrayOf(R.id.wide_name_1, R.id.wide_name_2, R.id.wide_name_3,
            R.id.wide_name_4, R.id.wide_name_5, R.id.wide_name_6)
        val timeIds = intArrayOf(R.id.wide_time_1, R.id.wide_time_2, R.id.wide_time_3,
            R.id.wide_time_4, R.id.wide_time_5, R.id.wide_time_6)
        val pairs = listOf(
            Prayer.FAJR to R.string.prayer_fajr, Prayer.SUNRISE to R.string.prayer_sunrise,
            Prayer.DHUHR to R.string.prayer_dhuhr, Prayer.ASR to R.string.prayer_asr,
            Prayer.MAGHRIB to R.string.prayer_maghrib, Prayer.ISHA to R.string.prayer_isha
        )
        val times = runCatching { Schedule.timesForDay(context, prefs, Calendar.getInstance()) }.getOrNull()
        guard(context) {
            setSizes(views, nameIds, 10f, scale)
            setSizes(views, timeIds, 12f, scale)
        }
        for (i in pairs.indices) {
            guard(context) {
                val on = current != null && pairs[i].first == current
                views.setTextViewText(nameIds[i], context.getString(pairs[i].second))
                views.setTextColor(nameIds[i], if (on) accent else ink)
                views.setTextViewText(timeIds[i], clock(times?.get(pairs[i].first) ?: -1))
                views.setTextColor(timeIds[i], if (on) accent else ink)
            }
        }
        // Rows go by priority as the widget shrinks; the times row is the last to go.
        guard(context) {
            views.setViewVisibility(
                R.id.wide_date, if (heightDp >= 110) android.view.View.VISIBLE else android.view.View.GONE
            )
            views.setViewVisibility(
                R.id.wide_name_row, if (heightDp >= 96) android.view.View.VISIBLE else android.view.View.GONE
            )
        }
        return views
    }

    /** Style (c). */
    fun ring(context: Context, widthDp: Int = 140, heightDp: Int = 140): RemoteViews {
        val prefs = Prefs(context)
        val views = RemoteViews(context.packageName, R.layout.widget_rafiq_ring)
        val now = System.currentTimeMillis()
        val next = runCatching { Schedule.nextPrayer(context, prefs, now) }.getOrNull()
        val previous = runCatching { Schedule.previousPrayer(context, prefs, now) }.getOrNull()
        val percent = if (next != null && previous != null && next.second > previous.second) {
            (((next.second - now).toDouble() / (next.second - previous.second)) * 100).toInt()
        } else 100
        guard(context) {
            views.setImageViewBitmap(R.id.ring_card, cardBitmap(context, prefs))
            views.setFloat(R.id.ring_card, "setAlpha", prefs.widgetOpacity.coerceIn(0, 100) / 100f)
            // The ring takes the smaller of the two sides, so it stays a circle when the card is not square.
            val side = minOf(widthDp, heightDp)
            val diameter = (side - 16).coerceIn(60, 300)
            views.setImageViewBitmap(
                R.id.ring_image, ringBitmap(context, percent, prefs.widgetAccent, diameter)
            )
            views.setTextViewText(
                R.id.ring_name, context.getString(next?.first?.label ?: R.string.app_name)
            )
            views.setTextColor(R.id.ring_name, prefs.widgetTextColor)
            views.setTextColor(R.id.ring_countdown, prefs.widgetTextColor)
            val ringScale = (minOf(widthDp, heightDp).toFloat() / 140f).coerceIn(0.7f, 1.6f) *
                (prefs.widgetTextScale.coerceIn(50, 200) / 100f)
            views.setTextViewTextSize(R.id.ring_name, android.util.TypedValue.COMPLEX_UNIT_SP, 13f * ringScale)
            views.setTextViewTextSize(R.id.ring_countdown, android.util.TypedValue.COMPLEX_UNIT_SP, 12f * ringScale)
        }
        guard(context) { chronometer(views, R.id.ring_countdown, next?.second) }
        return views
    }

    /** Style (d). */
    fun lines(context: Context, widthDp: Int = 320, heightDp: Int = 60): RemoteViews {
        val prefs = Prefs(context)
        val views = RemoteViews(context.packageName, R.layout.widget_rafiq_lines)
        val next = runCatching { Schedule.nextPrayer(context, prefs, System.currentTimeMillis()) }.getOrNull()
        val times = runCatching { Schedule.timesForDay(context, prefs, Calendar.getInstance()) }.getOrNull()
        guard(context) {
            views.setImageViewBitmap(R.id.lines_card, cardBitmap(context, prefs))
            views.setFloat(R.id.lines_card, "setAlpha", prefs.widgetOpacity.coerceIn(0, 100) / 100f)
            // «الصلاة القادمة: الفجر 05:11 ص | متبقي» and then the ticking countdown beside it.
            val name = context.getString(next?.first?.label ?: R.string.app_name)
            val at = next?.first?.let { times?.get(it) } ?: -1
            val label = context.getString(R.string.widget_next_fmt, name) + " " +
                TimeFmt.clock(at) + " | " + context.getString(R.string.widget_remaining)
            views.setTextViewText(R.id.lines_next, label)
            views.setTextColor(R.id.lines_next, prefs.widgetTextColor)
            views.setTextColor(R.id.lines_countdown, prefs.widgetTextColor)
            views.setTextViewText(R.id.lines_date, dateLine(context, prefs))
            views.setTextColor(R.id.lines_date, prefs.widgetTextColor)
            val scale = textScale(prefs, widthDp, 320)
            views.setTextViewTextSize(R.id.lines_next, android.util.TypedValue.COMPLEX_UNIT_SP, 13f * scale)
            views.setTextViewTextSize(R.id.lines_countdown, android.util.TypedValue.COMPLEX_UNIT_SP, 13f * scale)
            views.setTextViewTextSize(R.id.lines_date, android.util.TypedValue.COMPLEX_UNIT_SP, 11f * scale)
        }
        guard(context) { chronometer(views, R.id.lines_countdown, next?.second) }
        return views
    }

    fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val wide = manager.getAppWidgetIds(ComponentName(context, RafiqWidgetWide::class.java))
        if (wide != null && wide.isNotEmpty()) {
            val wideViews = wide(context)
            for (id in wide) manager.updateAppWidget(id, wideViews)
        }
        val lines = manager.getAppWidgetIds(ComponentName(context, RafiqWidgetLines::class.java))
        if (lines != null && lines.isNotEmpty()) {
            val linesViews = lines(context)
            for (id in lines) manager.updateAppWidget(id, linesViews)
        }
        val rings = manager.getAppWidgetIds(ComponentName(context, RafiqWidgetRing::class.java))
        if (rings != null && rings.isNotEmpty()) {
            val ringViews = ring(context)
            for (id in rings) manager.updateAppWidget(id, ringViews)
        }
    }

    /** His 12/24 choice, and never a ص/م marker, so a time always fits one line. */
    private fun clock(minutes: Int): String = TimeFmt.clockCompact(minutes)

    private fun countdown(millis: Long): String {
        val total = (millis / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return TimeFmt.digits(String.format(java.util.Locale.US, "%02d:%02d:%02d", h, m, s))
    }

    private fun cardDrawable(prefs: Prefs): Int {
        val name = when (prefs.widgetBgColor) {
            0xFFFFFFFF.toInt() -> "white"
            0xFFF2EDE3.toInt() -> "cream"
            0xFFD7AA77.toInt() -> "gold"
            0xFF1B1B1B.toInt() -> "ink"
            0xFF000000.toInt() -> "black"
            0x00000000 -> "none"
            else -> "charcoal"
        }
        val id = "widget_card_" + name + if (prefs.widgetBorder) "_b" else ""
        return when (id) {
            "widget_card_white" -> R.drawable.widget_card_white
            "widget_card_white_b" -> R.drawable.widget_card_white_b
            "widget_card_cream" -> R.drawable.widget_card_cream
            "widget_card_cream_b" -> R.drawable.widget_card_cream_b
            "widget_card_gold" -> R.drawable.widget_card_gold
            "widget_card_gold_b" -> R.drawable.widget_card_gold_b
            "widget_card_ink" -> R.drawable.widget_card_ink
            "widget_card_ink_b" -> R.drawable.widget_card_ink_b
            "widget_card_black" -> R.drawable.widget_card_black
            "widget_card_black_b" -> R.drawable.widget_card_black_b
            "widget_card_none" -> R.drawable.widget_card_none
            "widget_card_none_b" -> R.drawable.widget_card_none_b
            "widget_card_charcoal" -> R.drawable.widget_card_charcoal
            else -> R.drawable.widget_card_charcoal_b
        }
    }

    private fun paintBase(context: Context, views: RemoteViews, prefs: Prefs) {
        views.setInt(R.id.widget_card, "setBackgroundResource", cardDrawable(prefs))
        views.setFloat(R.id.widget_card, "setAlpha", prefs.widgetOpacity / 100f)
        val click = PendingIntent.getActivity(
            context, 0, com.abobakerahmed.rafiq.ui.MainActivity.intent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_card, click)
    }

    private fun size(prefs: Prefs, base: Float): Float = base * prefs.widgetTextScale / 100f

    fun large(context: Context, now: Long = System.currentTimeMillis()): RemoteViews {
        val prefs = Prefs(context)
        val views = RemoteViews(context.packageName, largeLayout(prefs))
        // Painting is guarded step by step: if one view cannot be set on this device, the rest of
        // the widget still carries its content instead of falling back to a stub.
        guard(context) { paintBase(context, views, prefs) }
        guard(context) { paintLarge(context, views, prefs, now) }
        return views
    }

    /** The launcher draws the widget, so it can carry only a face that ships in the app. */
    private fun largeLayout(prefs: Prefs): Int = when (prefs.widgetFont) {
        com.abobakerahmed.rafiq.ui.Fonts.FONT_UTHMANI -> R.layout.widget_rafiq_uthmani
        com.abobakerahmed.rafiq.ui.Fonts.FONT_DEVICE -> R.layout.widget_rafiq_sys
        else -> R.layout.widget_rafiq
    }

    /** Runs one step and remembers a failure instead of letting it stop the update. */
    private fun guard(context: Context, step: () -> Unit) {
        try {
            step()
        } catch (t: Throwable) {
            remember(context, t)
        }
    }

    /** Keeps the last failure where the settings screen can show it. */
    private fun remember(context: Context, t: Throwable) {
        android.util.Log.w("RafiqWidget", "widget update step failed", t)
        runCatching { Prefs(context).lastWidgetError = t.toString() }
    }

    private fun paintLarge(context: Context, views: RemoteViews, prefs: Prefs, now: Long) {

        val ink = prefs.widgetTextColor
        val accent = 0xFFD7AA77.toInt()
        val cal = Calendar.getInstance()
        val times = Schedule.timesForDay(context, prefs, cal)
        val next = Schedule.nextPrayer(context, prefs, now)
        val previous = Schedule.previousPrayer(context, prefs, now)

        // The next thing that will happen: a prayer, or the last third of the night when that
        // reminder is on and falls before the next prayer, the way his mockup shows it.
        var nextName = next?.let { context.getString(it.first.label) } ?: "—"
        var nextAt = next?.second
        val lastThird = lastThirdAt(context, prefs, now)
        if (lastThird != null && (nextAt == null || lastThird < nextAt)) {
            nextName = context.getString(R.string.widget_qiyam_label)
            nextAt = lastThird
        }
        views.setTextViewText(R.id.widget_next_label, nextName)
        views.setTextColor(R.id.widget_next_label, accent)
        views.setTextViewTextSize(R.id.widget_next_label, TypedValue.COMPLEX_UNIT_SP, size(prefs, 10f))
        val left = if (nextAt != null) countdown(nextAt - now) else "—"
        views.setTextViewText(R.id.widget_next_in, getString(context, R.string.widget_next_in_fmt, left))
        views.setTextColor(R.id.widget_next_in, accent)
        views.setTextViewTextSize(R.id.widget_next_in, TypedValue.COMPLEX_UNIT_SP, size(prefs, 15f))

        val clockText = clock(TimeFmt.minutesInZone(prefs, now))
        views.setTextViewText(R.id.widget_clock, clockText)
        views.setTextColor(R.id.widget_clock, ink)
        views.setTextViewTextSize(R.id.widget_clock, TypedValue.COMPLEX_UNIT_SP, size(prefs, 17f))

        views.setTextViewText(R.id.widget_hijri, Dates.hijri(cal, prefs.hijriOffset))
        views.setTextColor(R.id.widget_hijri, ink)
        views.setTextViewTextSize(R.id.widget_hijri, TypedValue.COMPLEX_UNIT_SP, size(prefs, 8f))

        views.setTextViewText(R.id.widget_greg, Dates.gregorian(cal))
        views.setTextColor(R.id.widget_greg, ink)
        views.setTextViewTextSize(R.id.widget_greg, TypedValue.COMPLEX_UNIT_SP, size(prefs, 8.5f))

        views.setTextViewText(R.id.widget_location, prefs.cityName ?: "")
        views.setTextColor(R.id.widget_location, ink)
        views.setTextViewTextSize(R.id.widget_location, TypedValue.COMPLEX_UNIT_SP, size(prefs, 8.5f))

        views.setViewVisibility(R.id.widget_hijri, if (prefs.widgetShowHijri) android.view.View.VISIBLE else android.view.View.GONE)
        views.setViewVisibility(R.id.widget_greg, if (prefs.widgetShowDate) android.view.View.VISIBLE else android.view.View.GONE)
        views.setViewVisibility(R.id.widget_location, if (prefs.widgetShowLocation) android.view.View.VISIBLE else android.view.View.GONE)
        views.setViewVisibility(R.id.widget_next_label, if (prefs.widgetShowCountdown) android.view.View.VISIBLE else android.view.View.GONE)
        views.setViewVisibility(R.id.widget_next_in, if (prefs.widgetShowCountdown) android.view.View.VISIBLE else android.view.View.GONE)

        // The bar fills the span between the prayer just past and the one coming.
        var progress = 0
        if (nextAt != null && previous != null && nextAt > previous.second) {
            progress = (((now - previous.second) * 100) / (nextAt - previous.second)).toInt().coerceIn(0, 100)
        }
        if (prefs.widgetShowProgress) {
            views.setViewVisibility(R.id.widget_progress, android.view.View.VISIBLE)
            // A bitmap of the bar, filled to the fraction: an ImageView and a bitmap are the
            // plainest thing RemoteViews carries, and it draws the same in any launcher.
            views.setImageViewBitmap(R.id.widget_progress, barBitmap(progress))
        } else {
            views.setViewVisibility(R.id.widget_progress, android.view.View.GONE)
        }

        val names = intArrayOf(
            R.id.widget_name_1, R.id.widget_name_2, R.id.widget_name_3,
            R.id.widget_name_4, R.id.widget_name_5, R.id.widget_name_6
        )
        val timeIds = intArrayOf(
            R.id.widget_time_1, R.id.widget_time_2, R.id.widget_time_3,
            R.id.widget_time_4, R.id.widget_time_5, R.id.widget_time_6
        )
        val cells = intArrayOf(
            R.id.widget_cell_1, R.id.widget_cell_2, R.id.widget_cell_3,
            R.id.widget_cell_4, R.id.widget_cell_5, R.id.widget_cell_6
        )
        for (index in largeOrder.indices) {
            val (prayer, labelRes) = largeOrder[index]
            views.setTextViewText(names[index], context.getString(labelRes))
            views.setTextViewText(timeIds[index], clock(times?.get(prayer) ?: -1))
            val on = next != null && prayer == next.first
            views.setTextColor(names[index], if (on) accent else ink)
            views.setTextColor(timeIds[index], if (on) accent else ink)
            views.setTextViewTextSize(names[index], TypedValue.COMPLEX_UNIT_SP, size(prefs, 8.5f))
            views.setTextViewTextSize(timeIds[index], TypedValue.COMPLEX_UNIT_SP, size(prefs, 10f))
            views.setViewVisibility(cells[index], if (prefs.widgetShowPrayers) android.view.View.VISIBLE else android.view.View.GONE)
        }
    }

    fun small(context: Context, now: Long = System.currentTimeMillis()): RemoteViews {
        val prefs = Prefs(context)
        val layout = if (prefs.widgetFont == com.abobakerahmed.rafiq.ui.Fonts.FONT_DEVICE) {
            R.layout.widget_rafiq_small_sys
        } else {
            R.layout.widget_rafiq_small
        }
        val views = RemoteViews(context.packageName, layout)
        guard(context) { paintBase(context, views, prefs) }
        guard(context) { paintSmall(context, views, prefs, now) }
        return views
    }

    private fun paintSmall(context: Context, views: RemoteViews, prefs: Prefs, now: Long) {

        val ink = prefs.widgetTextColor
        val accent = 0xFFD7AA77.toInt()
        // The same clock the big card uses, so the two never disagree about the next prayer.
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val times = Schedule.timesForDay(context, prefs, cal)
        val next = Schedule.nextPrayer(context, prefs, now)

        val names = intArrayOf(
            R.id.widget_name_1, R.id.widget_name_2, R.id.widget_name_3, R.id.widget_name_4, R.id.widget_name_5
        )
        val timeIds = intArrayOf(
            R.id.widget_time_1, R.id.widget_time_2, R.id.widget_time_3, R.id.widget_time_4, R.id.widget_time_5
        )
        for (index in smallOrder.indices) {
            val (prayer, labelRes) = smallOrder[index]
            views.setTextViewText(names[index], context.getString(labelRes))
            views.setTextViewText(timeIds[index], clock(times?.get(prayer) ?: -1))
            val on = next != null && prayer == next.first
            views.setTextColor(names[index], if (on) accent else ink)
            views.setTextColor(timeIds[index], if (on) accent else ink)
            views.setTextViewTextSize(names[index], TypedValue.COMPLEX_UNIT_SP, size(prefs, 11f))
            views.setTextViewTextSize(timeIds[index], TypedValue.COMPLEX_UNIT_SP, size(prefs, 13f))
        }
    }

    /** The countdown bar: a faint track with a gold fill up to [percent]. */
    private fun barBitmap(percent: Int): android.graphics.Bitmap {
        val w = 600
        val h = 12
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val radius = h / 2f
        val track = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x3DFFFFFF
        }
        canvas.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, track)
        val filled = (w * percent.coerceIn(0, 100)) / 100f
        if (filled > 0f) {
            val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFD7AA77.toInt()
            }
            canvas.drawRoundRect(0f, 0f, filled, h.toFloat(), radius, radius, fill)
        }
        return bmp
    }

    private fun getString(context: Context, id: Int, value: String): String =
        context.getString(id, value)

    /** The next last-third reminder, when that reminder is on and still ahead. */
    private fun lastThirdAt(context: Context, prefs: Prefs, now: Long): Long? {
        var best: Long? = null
        for (reminder in Reminders.all(prefs)) {
            if (!reminder.enabled || reminder.prayer != Reminders.LAST_THIRD) continue
            val at = Reminders.nextAt(context, prefs, reminder, now) ?: continue
            if (at <= now) continue
            if (best == null || at < best) best = at
        }
        return best
    }
}
