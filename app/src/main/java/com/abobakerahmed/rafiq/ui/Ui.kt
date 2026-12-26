package com.abobakerahmed.rafiq.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.abobakerahmed.rafiq.R

object Ui {

    /**
     * An empty state, in the one shape he asked for: a card of its own, the message centred inside
     * it in the faded reading colour. Every list in the app that can come up with nothing uses
     * this, so an empty list looks the same everywhere instead of a bare line of text.
     */
    fun emptyCard(context: Context, message: String): View =
        com.google.android.material.card.MaterialCardView(context).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(context, 8f) }
            radius = dp(context, 20f).toFloat()
            strokeWidth = dp(context, 1f)
            strokeColor = outline(context)
            setCardBackgroundColor(color(context, com.google.android.material.R.attr.colorSurfaceContainer))
            cardElevation = 0f
            addView(TextView(context).apply {
                text = message
                textSize = 13f
                setTextColor(onSurfaceVariant(context))
                gravity = android.view.Gravity.CENTER
                setPadding(dp(context, 14f), dp(context, 16f), dp(context, 14f), dp(context, 16f))
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })
        }

    fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun color(context: Context, attr: Int, fallback: Int = Color.GRAY): Int {
        val ta = context.obtainStyledAttributes(intArrayOf(attr))
        val c = ta.getColor(0, fallback)
        ta.recycle()
        return c
    }

    fun primary(context: Context) = color(context, com.google.android.material.R.attr.colorPrimary)

    /** The colour that reads on a filled accent: black on a light accent, white on a dark one. */
    fun inkOn(color: Int): Int =
        if (0.299 * android.graphics.Color.red(color) + 0.587 * android.graphics.Color.green(color) +
            0.114 * android.graphics.Color.blue(color) > 160
        ) android.graphics.Color.BLACK else android.graphics.Color.WHITE

    /** The ink for the app's accent, for anything drawn on top of it: the theme carries the pair. */
    fun onAccent(context: Context): Int = color(context, com.google.android.material.R.attr.colorOnPrimary)



    /** The name resource of an accent in the mode in use, for a list that resolves its own labels. */
    fun accentLabelRes(context: Context, accent: com.abobakerahmed.rafiq.core.Accent): Int {
        if (accent != com.abobakerahmed.rafiq.core.Accent.NEUTRAL) return accent.label
        val dark = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        return if (dark) com.abobakerahmed.rafiq.R.string.accent_silver
        else com.abobakerahmed.rafiq.R.string.accent_charcoal
    }

    /** The name of an accent in the mode in use: the neutral entry is charcoal on light, silver on dark. */
    fun accentLabel(context: Context, accent: com.abobakerahmed.rafiq.core.Accent): String {
        if (accent != com.abobakerahmed.rafiq.core.Accent.NEUTRAL) return context.getString(accent.label)
        val dark = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        return context.getString(
            if (dark) com.abobakerahmed.rafiq.R.string.accent_silver
            else com.abobakerahmed.rafiq.R.string.accent_charcoal
        )
    }

    /** The accent as it is drawn in the mode in use: dark on a light surface, the exact colour on a dark one. */
    fun accentToken(context: Context, accent: com.abobakerahmed.rafiq.core.Accent): Int {
        val dark = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        return androidx.core.content.ContextCompat.getColor(
            context, if (dark) accent.colorResDark else accent.colorRes
        )
    }

    /** The accent's own colour, unchanged by the mode: for the widget, whose colours the user picks. */
    fun accentExact(context: Context, accent: com.abobakerahmed.rafiq.core.Accent): Int =
        androidx.core.content.ContextCompat.getColor(context, accent.colorResDark)

    /**
     * The accent as the app's own theme draws it. [accentToken] follows the phone's night mode,
     * which is right for a system surface and wrong for a settings list: in a charcoal theme on a
     * phone set to day, it handed back the darkened pair and painted gold as dark brown.
     */
    fun accentThemed(context: Context, accent: com.abobakerahmed.rafiq.core.Accent): Int {
        val dark = com.abobakerahmed.rafiq.core.ThemeManager.isDark(
            com.abobakerahmed.rafiq.core.Prefs(context),
            (context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        )
        return androidx.core.content.ContextCompat.getColor(
            context, if (dark) accent.colorResDark else accent.colorRes
        )
    }

    /**
     * An icon as the launcher composites it: the adaptive layers drawn at the given size and then
     * masked, circle or squircle. A flat picture of the foreground would not show what he gets.
     */
    fun iconPreview(context: Context, res: Int, sizePx: Int, squircle: Boolean): android.graphics.Bitmap {
        val full = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
        val layers = android.graphics.Canvas(full)
        runCatching {
            val d = androidx.core.content.ContextCompat.getDrawable(context, res)!!
            d.setBounds(0, 0, sizePx, sizePx)
            // An adaptive icon is drawn layer by layer here: the background and the foreground are
            // what the launcher puts on the screen. The monochrome layer is the system's themed
            // mask, not part of the picture, and drawing it would show a shape that is not there.
            val plain = androidx.core.graphics.drawable.DrawableCompat.unwrap<android.graphics.drawable.Drawable>(d)
            if (plain is android.graphics.drawable.AdaptiveIconDrawable) {
                plain.background?.let { it.setBounds(0, 0, sizePx, sizePx); it.draw(layers) }
                plain.foreground?.let { it.setBounds(0, 0, sizePx, sizePx); it.draw(layers) }
            } else {
                d.draw(layers)
            }
        }
        val out = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        val clip = android.graphics.Path()
        if (squircle) {
            val r = sizePx * 0.22f
            clip.addRoundRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), r, r, android.graphics.Path.Direction.CW)
        } else {
            clip.addCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, android.graphics.Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawBitmap(full, 0f, 0f, null)
        canvas.restore()
        return out
    }

    /**
     * The mark on its own, with no background and no mask: what the "no background" style looks
     * like on the launcher, where only the foreground layer is drawn.
     */
    /** The mark alone, drawn from the icon's own foreground layer, at the size asked for. */
    fun plainMark(context: Context, res: Int, sizePx: Int): android.graphics.Bitmap {
        val out = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        runCatching {
            val d = androidx.core.content.ContextCompat.getDrawable(context, res)!!
            d.setBounds(0, 0, sizePx, sizePx)
            val plain = androidx.core.graphics.drawable.DrawableCompat.unwrap<android.graphics.drawable.Drawable>(d)
            if (plain is android.graphics.drawable.AdaptiveIconDrawable) {
                plain.foreground?.let { it.setBounds(0, 0, sizePx, sizePx); it.draw(canvas) }
            } else {
                d.draw(canvas)
            }
        }
        return out
    }

    /**
     * The mark with no background at all. Where the mark's own colour would sink into what is
     * behind it, a thin rim is drawn OUTSIDE the silhouette in the theme's neutral: the glyph's
     * own pixels are punched out of the rim, so the inside of the mark stays exactly his colour
     * and only the edge carries the neutral.
     */
    fun iconMarkOnly(context: Context, res: Int, sizePx: Int, contour: Int = 0): android.graphics.Bitmap {
        val mark = plainMark(context, res, sizePx)
        val out = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        if (contour != 0) {
            val rim = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
            val rimCanvas = android.graphics.Canvas(rim)
            val r = (sizePx / 40f).coerceAtLeast(1.5f)
            // The rim is the mark itself, tinted and shifted, drawn from the finished bitmap rather
            // than from the drawable: nothing here mutates a drawable, so no tint can leak into the
            // filled previews drawn from the same resource.
            val tint = android.graphics.Paint().apply {
                colorFilter = android.graphics.PorterDuffColorFilter(
                    contour, android.graphics.PorterDuff.Mode.SRC_IN
                )
                isAntiAlias = true
            }
            val dirs = arrayOf(
                -1f to 0f, 1f to 0f, 0f to -1f, 0f to 1f,
                -0.7f to -0.7f, 0.7f to -0.7f, -0.7f to 0.7f, 0.7f to 0.7f
            )
            for ((dx, dy) in dirs) {
                rimCanvas.drawBitmap(mark, dx * r, dy * r, tint)
            }
            // Punch the mark out of the rim: nothing neutral is left inside the silhouette.
            rimCanvas.drawBitmap(
                mark, 0f, 0f,
                android.graphics.Paint().apply {
                    xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
                }
            )
            canvas.drawBitmap(rim, 0f, 0f, null)
        }
        canvas.drawBitmap(mark, 0f, 0f, null)
        return out
    }

    /** That picture cut to the shape a launcher uses, for a style that has no background to show. */
    fun maskTo(bitmap: android.graphics.Bitmap, squircle: Boolean): android.graphics.Bitmap {
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val out = android.graphics.Bitmap.createBitmap(bitmap.width, bitmap.height, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        val path = android.graphics.Path()
        if (squircle) {
            path.addRoundRect(
                android.graphics.RectF(0f, 0f, w, h), w * 0.22f, w * 0.22f,
                android.graphics.Path.Direction.CW
            )
        } else {
            path.addCircle(w / 2f, h / 2f, w / 2f, android.graphics.Path.Direction.CW)
        }
        canvas.clipPath(path)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        return out
    }

    /** The colour a preview's ink actually is, read from the drawn pixels rather than assumed. */
    fun inkOf(bitmap: android.graphics.Bitmap): Int {
        var r = 0L; var g = 0L; var b = 0L; var n = 0L
        val px = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(px, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        for (c in px) {
            if (android.graphics.Color.alpha(c) > 200) {
                r += android.graphics.Color.red(c); g += android.graphics.Color.green(c); b += android.graphics.Color.blue(c); n++
            }
        }
        if (n == 0L) return 0
        return android.graphics.Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    }

    /** WCAG contrast ratio, so "can this be read on that" is a number and not a guess. */
    fun contrastRatio(a: Int, b: Int): Float {
        fun lin(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        fun lum(c: Int) = 0.2126 * lin(android.graphics.Color.red(c)) +
            0.7152 * lin(android.graphics.Color.green(c)) + 0.0722 * lin(android.graphics.Color.blue(c))
        val la = lum(a); val lb = lum(b)
        val hi = maxOf(la, lb); val lo = minOf(la, lb)
        return ((hi + 0.05) / (lo + 0.05)).toFloat()
    }

    /** The ink that belongs on that accent in the mode in use. */
    fun accentInk(context: Context, accent: com.abobakerahmed.rafiq.core.Accent): Int {
        val dark = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        return androidx.core.content.ContextCompat.getColor(
            context, if (dark) accent.onResDark else accent.onRes
        )
    }
    /** Whether the app's own theme is a dark one, read the way the rest of the app reads it. */
    fun darkTheme(context: Context): Boolean = com.abobakerahmed.rafiq.core.ThemeManager.isDark(
        com.abobakerahmed.rafiq.core.Prefs(context),
        (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    )

    /**
     * The mushaf's page ink. The page was written in a near-white that reads harsh on a dark screen;
     * it is the app's own silver instead (the same #C3CBD1 the widget's automatic colour resolves),
     * and the light theme keeps the dark ink it always had. Nothing outside the mushaf uses this.
     */
    fun mushafInk(context: Context): Int =
        if (darkTheme(context)) 0xFFC3CBD1.toInt() else onSurface(context)

    fun onSurface(context: Context) = color(context, com.google.android.material.R.attr.colorOnSurface)
    fun onSurfaceVariant(context: Context) = color(context, com.google.android.material.R.attr.colorOnSurfaceVariant)
    fun primaryContainer(context: Context) = color(context, com.google.android.material.R.attr.colorPrimaryContainer)
    /**
     * The ink a chosen-colour ring is drawn in: black on the light theme, white on the dark one.
     * The theme decides it, not the swatch, so one ring reads the same wherever it appears.
     */
    fun swatchInk(context: Context): Int {
        val dark = com.abobakerahmed.rafiq.core.ThemeManager.isDark(
            com.abobakerahmed.rafiq.core.Prefs(context),
            (context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        )
        return if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    }

    /** One plain colour circle. */
    fun swatchPlain(colour: Int): android.graphics.drawable.Drawable =
        android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(colour)
        }

    /**
     * The one mark a colour circle wears when it is the chosen one: a ring of the theme's ink, a
     * clear gap, then the colour. Every colour row in the app draws it through here — the widget's
     * accent, background, text and border rows, the interface accent palette, and the occasion's
     * colour list — so the mark cannot differ from one screen to the next.
     */
    fun swatchMarked(
        context: Context,
        inner: android.graphics.drawable.Drawable,
        on: Boolean,
        ink: Int
    ): android.graphics.drawable.Drawable {
        if (!on) return inner
        val ring = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setStroke(dp(context, 2f), ink)
        }
        return android.graphics.drawable.LayerDrawable(arrayOf(ring, inner)).apply {
            val gap = dp(context, 4f)
            setLayerInset(1, gap, gap, gap, gap)
        }
    }

    /**
     * The app's one colour list, in his order: the automatic entry first, then the seven accents.
     * The interface palette, the occasion's colour list and the full-screen accent list all read
     * this, so there is one list in the app and not several that happen to agree.
     */
    fun accentPalette(): List<com.abobakerahmed.rafiq.core.Accent?> =
        listOf(null) + listOf(
            com.abobakerahmed.rafiq.core.Accent.GOLD,
            com.abobakerahmed.rafiq.core.Accent.CREAM,
            com.abobakerahmed.rafiq.core.Accent.TEAL,
            com.abobakerahmed.rafiq.core.Accent.JADE,
            com.abobakerahmed.rafiq.core.Accent.SCIENCE_BLUE,
            com.abobakerahmed.rafiq.core.Accent.FIREBRICK,
            com.abobakerahmed.rafiq.core.Accent.DEEP_SKY_BLUE
        )

    /** The two colours the automatic entry stands for, split down its middle: silver and charcoal. */
    private const val AUTO_SILVER = 0xFFC3CBD1.toInt()
    private const val AUTO_CHARCOAL = 0xFF1E1E1E.toInt()

    /**
     * One entry of [accentPalette] as a circle, the same in every row that offers the list: the
     * automatic entry is the two colours it stands for, split down the middle, and the chosen one
     * wears the one ring the whole app uses. The interface palette and the occasion's colour list
     * draw through here, so the two cannot drift apart.
     */
    fun paletteSwatch(
        context: Context,
        accent: com.abobakerahmed.rafiq.core.Accent?,
        on: Boolean
    ): android.graphics.drawable.Drawable {
        val inner: android.graphics.drawable.Drawable = if (accent == null) {
            SplitCircle(AUTO_SILVER, AUTO_CHARCOAL, null, 0f)
        } else {
            swatchPlain(accentThemed(context, accent))
        }
        return swatchMarked(context, inner, on, swatchInk(context))
    }

    fun outline(context: Context) = color(context, com.google.android.material.R.attr.colorOutlineVariant)
    fun surfaceHigh(context: Context) = color(context, com.google.android.material.R.attr.colorSurfaceContainerHigh)

    /**
     * The faded background of an unselected chip or segment. It is one token for the whole app, so
     * every chip row reads the same: in the dark themes the raised surface, and on the light page a
     * faded tone, because the raised surface there is the page itself and the chip vanished into it.
     */
    fun chipSurface(context: Context): Int =
        if (darkTheme(context)) surfaceHigh(context)
        else androidx.core.content.ContextCompat.getColor(context, com.abobakerahmed.rafiq.R.color.chip_bg_light)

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
    ): com.google.android.material.card.MaterialCardView =
        build(context, context.getString(titleRes), iconRes, trailing, leading)

    /** The same band with a title that is not a fixed string, such as a record's own stamp. */
    fun build(
        context: android.content.Context,
        title: CharSequence,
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
        // A page can ask for a title with no mark at all by passing 0.
        if (iconRes != 0) row.addView(android.widget.ImageView(context).apply {
            setImageResource(iconRes)
            imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(context))
            layoutParams = android.widget.LinearLayout.LayoutParams(
                Ui.dp(context, ICON_DP), Ui.dp(context, ICON_DP)
            )
        })
        row.addView(android.widget.TextView(context).apply {
            text = title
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
