package com.abobakerahmed.rafiq.ui.adhkar

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.res.ResourcesCompat
import androidx.fragment.app.Fragment
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Adhkar
import com.abobakerahmed.rafiq.core.Dates
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.TimeFmt
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Calendar
import java.util.Locale

/**
 * The adhkar of the day: the nine categories as cards in one row, then each dhikr as a card with
 * what is left of it, where it comes from, and a star for the favourites.
 */
class AdhkarFragment : Fragment(), com.abobakerahmed.rafiq.ui.PageRebuild {
    /** Builds this page again where it stands, from the resources as they are now. */
    override fun rebuildPage() {
        runCatching { onViewCreated(requireView(), null) }
    }


    private lateinit var prefs: Prefs
    private lateinit var container: LinearLayout
    private lateinit var groupsRow: HorizontalScrollView
    private lateinit var starButton: ImageView
    private var groupIndex = 0
    private var counts: MutableMap<String, Int> = mutableMapOf()

    /** «تحميل خط محلي» from this page's own list: the file is copied in and becomes the face here. */
    private val adhkarPickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        val path = com.abobakerahmed.rafiq.ui.Fonts.importFont(requireContext(), uri)
        if (path == null) {
            Toast.makeText(requireContext(), getString(R.string.font_file_failed), Toast.LENGTH_LONG).show()
            return@registerForActivityResult
        }
        prefs.fontFile = path
        prefs.adhkarFont = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
        Toast.makeText(requireContext(), getString(R.string.font_file_ok), Toast.LENGTH_SHORT).show()
        render()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        prefs = Prefs(ctx)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.color(ctx, android.R.attr.colorBackground))
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), 0)
        }
        groupIndex = savedInstanceState?.getInt("group") ?: 0
        root.addView(headerCard())
        groupsRow = HorizontalScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8f) }
            isHorizontalScrollBarEnabled = false
            // The row scrolls sideways; the fade softens the chip that is half off the edge.
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(Ui.dp(ctx, 28f))
            clipToPadding = false
        }
        // The chips row scrolls sideways, so the last chip runs past the edge. A foreground
        // gradient on the row itself fades that chip into the page background; a foreground never
        // takes part in measurement, so it cannot steal the list's height the way an overlay does.
        val fadeCtx = ctx
        groupsRow.foreground = object : android.graphics.drawable.Drawable() {
            private val paint = android.graphics.Paint()
            override fun draw(canvas: android.graphics.Canvas) {
                val edge = Ui.dp(fadeCtx, 44f).toFloat()
                val bg = Ui.color(fadeCtx, android.R.attr.colorBackground)
                paint.shader = android.graphics.LinearGradient(
                    0f, 0f, edge, 0f, bg, bg and 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, edge, bounds.height().toFloat(), paint)
            }

            override fun setAlpha(alpha: Int) {}
            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
            override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
        }
        root.addView(groupsRow)
        val scroll = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            isFillViewport = true
            clipToPadding = false
            setPadding(0, Ui.dp(ctx, 8f), 0, Ui.dp(ctx, 8f))
        }
        this.container = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(this.container)
        root.addView(scroll)
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        render()
    }

    /** The size can be changed from the settings while this page is in the back stack. */
    private var shownScale = 0
    private var shownDay = ""

    /** Fires at the next midnight, so a page left open resets its counts when the day turns. */
    private val midnightTick = object : Runnable {
        override fun run() {
            if (!isResumed) return
            render()
            armMidnight()
        }
    }

    private val midnightHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun armMidnight() {
        midnightHandler.removeCallbacks(midnightTick)
        val now = Calendar.getInstance()
        val next = (now.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 1)
            set(Calendar.MILLISECOND, 0)
        }
        midnightHandler.postDelayed(midnightTick, (next.timeInMillis - now.timeInMillis).coerceAtLeast(1000L))
    }

    override fun onPause() {
        midnightHandler.removeCallbacks(midnightTick)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        armMidnight()
        val wanted = prefs.adhkarTextScale
        // A new day starts every count from zero, even when the app was left open across midnight.
        val day = todayKey()
        if (shownScale != 0 && (shownScale != wanted || shownDay != day)) render()
        shownScale = wanted
        shownDay = day
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("group", groupIndex)
    }

    private fun todayKey(): String {
        val c = Calendar.getInstance()
        return String.format(
            Locale.US, "%04d-%02d-%02d",
            c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)
        )
    }

    // ---------- the header ----------

    private fun headerCard(): View {
        val ctx = requireContext()
        starButton = com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_star_solid) {
            prefs.adhkarFavouritesOnly = !prefs.adhkarFavouritesOnly
            // Opening the favourites leaves any open teaching guide behind: the star is the
            // favourites page, not a way back into the guide.
            if (prefs.adhkarFavouritesOnly) learnId = null
            render()
        }.apply { layoutParams = (layoutParams as LinearLayout.LayoutParams).apply { marginStart = 0 } }
        return com.abobakerahmed.rafiq.ui.Headers.build(
            ctx, R.string.adhkar_title_full, R.drawable.ic_beads,
            trailing = listOf(starButton)
        )
    }

    /** Zeroes today's counts for the group on screen. */
    private fun resetToday() {
        val group = com.abobakerahmed.rafiq.core.Adhkar.groups().getOrNull(groupIndex) ?: return
        counts = mutableMapOf()
        prefs.setAdhkarProgress(group.id, todayKey(), counts)
        render()
    }

    private fun pickTextScale() {
        val values = listOf(85, 100, 110, 125)
        val labels = values.map { getString(R.string.percent_fmt, TimeFmt.digits(it.toString())) }.toTypedArray()
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.size_adhkar)
            .setSingleChoiceItems(labels, values.indexOf(prefs.adhkarTextScale).coerceAtLeast(0)) { dialog, which ->
                prefs.adhkarTextScale = values[which]
                dialog.dismiss()
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickFont() {
        // The one list the rest of the app uses, read from Fonts so the adhkar page cannot offer a
        // different set of faces from the settings row that sets the same value.
        val values = com.abobakerahmed.rafiq.ui.Fonts.values()
        val names = com.abobakerahmed.rafiq.ui.Fonts.choices(requireContext()).toTypedArray()
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.settings_adhkar_font)
            .setSingleChoiceItems(names, values.indexOf(prefs.adhkarFont).coerceAtLeast(0)) { dialog, which ->
                val choice = values[which]
                if (choice == com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE) {
                    // A file the phone holds, chosen here the same way the settings row does it.
                    adhkarPickFile.launch(arrayOf("*/*"))
                    dialog.dismiss()
                    return@setSingleChoiceItems
                }
                prefs.adhkarFont = choice
                dialog.dismiss()
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ---------- the page ----------

    /** Which teaching guide is open, or null when the adhkar themselves are showing. */
    private var learnId: String? = null

    /**
     * The teaching guides, in the order they are offered: the prayer, wudu, then the full bath.
     * One list, read by both the tab row and the chips, so a new guide cannot appear in one place
     * and be missing from the other.
     */
    private val guides = listOf(
        "salah" to R.string.learn_salah,
        "wudu" to R.string.learn_wudu,
        "ghusl" to R.string.learn_ghusl
    )

    /** «تعلم الصلاة» and «تعلم الوضوء» and «تعلم غسل الجنابة», side by side across the width. */
    private fun learnTabs(): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 8f) }
        }
        for ((id, labelRes) in guides) {
            val on = learnId == id
            val tab = TextView(ctx).apply {
                setText(labelRes)
                textSize = 14f
                gravity = android.view.Gravity.CENTER
                typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
                setTextColor(if (on) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx))
                setPadding(0, Ui.dp(ctx, 12f), 0, Ui.dp(ctx, 12f))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = Ui.dp(ctx, 14f).toFloat()
                    setColor(android.graphics.Color.TRANSPARENT)
                    if (on) setStroke(Ui.dp(ctx, 1.5f), Ui.primary(ctx))
                    else setStroke(Ui.dp(ctx, 1f), Ui.outline(ctx))
                }
                isClickable = true
                setOnClickListener {
                    learnId = id
                    prefs.adhkarFavouritesOnly = false
                    buildTabsAgain()
                    render()
                }
            }
            row.addView(tab)
            if (id != guides.last().first) row.addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 8f), 1)
            })
        }
        tabsRow = row
        return row
    }

    private var tabsRow: LinearLayout? = null

    /** Rebuilds the two tabs in place, so their selected state follows the choice. */
    private fun buildTabsAgain() {
        val parent = tabsRow?.parent as? android.view.ViewGroup ?: return
        val index = parent.indexOfChild(tabsRow)
        parent.removeViewAt(index)
        parent.addView(learnTabs(), index)
    }

    /** The open guide: every step with its drawing, its text and where it comes from. */
    private fun renderGuide(guide: com.abobakerahmed.rafiq.core.LearnContent.Guide) {
        val ctx = requireContext()
        // The title and the intro sit in a card of their own: nothing on this page is drawn
        // straight on the background.
        val head = com.google.android.material.card.MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 8f) }
            radius = Ui.dp(ctx, 18f).toFloat()
            strokeWidth = Ui.dp(ctx, 1f)
            strokeColor = Ui.outline(ctx)
            setCardBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer))
            cardElevation = 0f
        }
        val headInner = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 12f), Ui.dp(ctx, 14f), Ui.dp(ctx, 12f))
        }
        headInner.addView(TextView(ctx).apply {
            text = guide.title
            textSize = 20f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.primary(ctx))
        })
        headInner.addView(TextView(ctx).apply {
            text = guide.intro
            textSize = 12.5f
            setTextColor(Ui.onSurfaceVariant(ctx))
            setPadding(0, Ui.dp(ctx, 6f), 0, 0)
            setLineSpacing(Ui.dp(ctx, 3f).toFloat(), 1f)
        })
        head.addView(headInner)
        container.addView(head)
        for ((index, step) in guide.steps.withIndex()) {
            container.addView(stepCard(index + 1, step))
        }
    }

    private fun stepCard(number: Int, step: com.abobakerahmed.rafiq.core.LearnContent.Step): View {
        val ctx = requireContext()
        val card = com.google.android.material.card.MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 8f) }
            radius = Ui.dp(ctx, 18f).toFloat()
            strokeWidth = Ui.dp(ctx, 1f)
            strokeColor = Ui.outline(ctx)
            setCardBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer))
            cardElevation = 0f
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(Ui.dp(ctx, 10f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), Ui.dp(ctx, 10f))
        }
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 10f), 0, 0, 0)
        }
        column.addView(TextView(ctx).apply {
            text = com.abobakerahmed.rafiq.core.TimeFmt.digits(number.toString()) + ". " + step.title
            textSize = 14f
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(Ui.primary(ctx))
        })
        column.addView(TextView(ctx).apply {
            text = step.text
            textSize = 12.5f
            setTextColor(Ui.onSurface(ctx))
            setPadding(0, Ui.dp(ctx, 3f), 0, 0)
            setLineSpacing(Ui.dp(ctx, 3f).toFloat(), 1f)
        })
        if (step.difference.isNotEmpty()) column.addView(TextView(ctx).apply {
            text = step.difference
            textSize = 11f
            setTextColor(Ui.onSurfaceVariant(ctx))
            setPadding(0, Ui.dp(ctx, 4f), 0, 0)
            setLineSpacing(Ui.dp(ctx, 2f).toFloat(), 1f)
        })
        column.addView(TextView(ctx).apply {
            text = (if (step.required) getString(R.string.learn_required) else getString(R.string.learn_sunnah)) +
                "  ·  " + step.source
            textSize = 10.5f
            setTextColor(Ui.onSurfaceVariant(ctx))
            setPadding(0, Ui.dp(ctx, 5f), 0, 0)
        })
        row.addView(column, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(row)
        return card
    }

    private fun render() {
        val ctx = requireContext()
        val groups = Adhkar.groups()
        val favouritesOnly = prefs.adhkarFavouritesOnly
        starButton.imageTintList = android.content.res.ColorStateList.valueOf(
            if (favouritesOnly) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx)
        )

        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        for ((i, g) in groups.withIndex()) {
            // While a teaching guide is open no group chip is selected either, so exactly one chip
            // in the row can ever carry the accent border.
            val groupName = if (com.abobakerahmed.rafiq.core.Dates.isArabic()) g.titleAr else g.titleEn
            row.addView(groupCard(groupName, !favouritesOnly && learnId == null && i == groupIndex) {
                // One selection across the whole row: choosing a group closes any open guide.
                learnId = null
                groupIndex = i
                prefs.adhkarFavouritesOnly = false
                render()
            })
        }
        // The teaching guides sit at the end of the same row, and only one can be open.
        for ((id, labelRes) in guides) {
            row.addView(groupCard(getString(labelRes), learnId == id) {
                // A tap opens the guide and keeps it open. Tapping the same card again used to close
                // it and fall back to whichever adhkar card was last chosen.
                learnId = id
                prefs.adhkarFavouritesOnly = false
                render()
            })
        }
        groupsRow.removeAllViews()
        groupsRow.addView(row)
        groupsRow.visibility = if (favouritesOnly) View.GONE else View.VISIBLE
        // The teaching chips sit at the far end of a horizontal scroller, so the chip that opens a
        // guide can be off screen the moment the guide appears, leaving the row with no selected
        // chip at all. Bring the open chip into view so the selection is always visible.
        val openChip = learnId?.let { open ->
            val at = guides.indexOfFirst { it.first == open }
            if (at < 0) null else row.getChildAt(groups.size + at)
        }
        openChip?.let { chip ->
            // Wait for the row to be laid out before scrolling: before layout the chip has no
            // width and the offset comes out wrong.
            val scroll = object : Runnable {
                override fun run() {
                    if (chip.width == 0 || groupsRow.width == 0) {
                        groupsRow.post(this)
                        return
                    }
                    val max = (groupsRow.getChildAt(0).width - groupsRow.width).coerceAtLeast(0)
                    val target = chip.left - (groupsRow.width - chip.width) / 2
                    groupsRow.scrollTo(target.coerceIn(0, max), 0)
                }
            }
            groupsRow.post(scroll)
        }

        container.removeAllViews()
        // The adhkar always render. A teaching guide opens as a section at the top of the same
        // page and never takes the list's place, so the list can never end up missing.
        // An open guide is the page: the list and the favourites under it go away while it is open.
        learnId?.let {
            renderGuide(com.abobakerahmed.rafiq.core.LearnContent.guide(it))
            return
        }
        val favourites = prefs.adhkarFavourites()
        if (favouritesOnly) {
            val items = Adhkar.all().filter { favourites.contains(it.second.id) }
            if (items.isNotEmpty()) {
                for ((group, dhikr) in items) container.addView(card(dhikr, group.id, favourites))
                return
            }
            // Nothing starred yet: the page says so. It must never quietly turn itself back into
            // the whole list, which is what made non-favourites appear on the favourites screen.
            container.addView(TextView(ctx).apply {
                setText(R.string.adhkar_no_favourites)
                textSize = 12.5f
                setTextColor(Ui.onSurfaceVariant(ctx))
                setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 14f), Ui.dp(ctx, 6f), Ui.dp(ctx, 6f))
            })
            return
        }

        val group = groups[groupIndex.coerceIn(0, groups.size - 1)]
        counts = prefs.adhkarProgress(group.id, todayKey())
        for (dhikr in group.items) container.addView(card(dhikr, group.id, favourites))
        // The closing note is a card of its own, like everything else on the page.
        container.addView(com.google.android.material.card.MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = Ui.dp(ctx, 10f) }
            radius = Ui.dp(ctx, 16f).toFloat()
            strokeWidth = Ui.dp(ctx, 1.2f)
            strokeColor = Ui.outline(ctx)
            setCardBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer))
            cardElevation = 0f
            addView(TextView(ctx).apply {
                text = getString(R.string.adhkar_note)
                textSize = 12f
                setTextColor(Ui.onSurfaceVariant(ctx))
                setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 14f), Ui.dp(ctx, 14f), Ui.dp(ctx, 14f))
            })
        })
    }

    private fun note(text: String) = TextView(requireContext()).apply {
        this.text = text
        textSize = 12f
        setTextColor(Ui.onSurfaceVariant(requireContext()))
        setPadding(Ui.dp(requireContext(), 6f), Ui.dp(requireContext(), 8f), 0, 0)
    }

    /** One category as a card in the single row at the top. */
    private fun groupCard(label: String, selected: Boolean, onClick: () -> Unit): View {
        val ctx = requireContext()
        val card = MaterialCardView(ctx).apply {
            // Free width, so each name shows on one line; one height for all of them.
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(ctx, 38f)
            ).apply { marginEnd = Ui.dp(ctx, 6f) }
            radius = Ui.dp(ctx, 16f).toFloat()
            strokeWidth = Ui.dp(ctx, 1.2f)
            strokeColor = if (selected) Ui.primary(ctx) else Ui.outline(ctx)
            setCardBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer))
            cardElevation = 0f
            isClickable = true
            setOnClickListener { onClick() }
        }
        card.addView(TextView(ctx).apply {
            text = label
            textSize = 12.5f
            gravity = Gravity.CENTER
            typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
            setTextColor(if (selected) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(Ui.dp(ctx, 10f), Ui.dp(ctx, 4f), Ui.dp(ctx, 10f), Ui.dp(ctx, 4f))
        })
        return card
    }

    private fun card(dhikr: com.abobakerahmed.rafiq.core.Dhikr, group: String, favourites: Set<String>): View {
        val ctx = requireContext()
        val count = counts[dhikr.id] ?: 0
        val done = count >= dhikr.repeat
        val card = MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 10f) }
            setCardBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer))
            radius = Ui.dp(ctx, 20f).toFloat()
            strokeWidth = Ui.dp(ctx, 1f)
            strokeColor = if (done) Ui.primary(ctx) else Ui.outline(ctx)
            cardElevation = 0f
            isClickable = true
            alpha = if (done) 0.55f else 1f
        }
        val inner = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            // Compact, with a little air at the top so the first line of the dhikr never touches
            // the card's edge.
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 8f), Ui.dp(ctx, 12f), Ui.dp(ctx, 4f))
        }
        val face = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, prefs.adhkarFont)
        // The basmala or the taawwudh, when the dhikr carries one, takes its own line.
        var opening = ""
        // The mushaf's rub-el-hizb mark (U+06DE) sits in some stored texts. It is a page marker of
        // the printed Quran, not part of a dhikr, and at large sizes it reads as a black dot, so it
        // is taken out of the text itself.
        // The same two clean-ups the tafsir gets: a mark with no letter under it is not drawn, and
        // the Quranic marks the chosen face has no glyph for give way to the standard ones.
        // Ayat al-Kursi and the other Quranic adhkar are sacred text on this screen too: the Hafs
        // face gets the two substitutions it needs, any other face takes the text as stored.
        var bodyText = Adhkar.body(ctx, dhikr).let {
            if (com.abobakerahmed.rafiq.ui.Fonts.isUthmaniFace(ctx, prefs.adhkarFont))
                com.abobakerahmed.rafiq.core.ArabicText.forHafs(it) else it
        }
        for (candidate in listOf(
            com.abobakerahmed.rafiq.core.Quran.basmala(ctx),
            getString(R.string.taawwudh)
        )) {
            val rest = com.abobakerahmed.rafiq.core.Quran.afterPrefix(bodyText, candidate)
            if (rest != null && rest.isNotEmpty()) {
                opening = candidate
                bodyText = rest
                break
            }
        }
        if (opening.isNotEmpty()) {
            inner.addView(TextView(ctx).apply {
                this.text = if (com.abobakerahmed.rafiq.ui.Fonts.isUthmaniFace(ctx, prefs.adhkarFont))
                    com.abobakerahmed.rafiq.core.ArabicText.forHafs(opening) else opening
                tag = com.abobakerahmed.rafiq.ui.Fonts.KEEP_TAG
                typeface = face ?: ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
                textSize = 16f * (prefs.adhkarTextScale.coerceIn(50, 200) / 100f)
                // The mushaf's ink, so the ayah reads the same silver on a dark screen as the page does.
                setTextColor(if (done) Ui.onSurfaceVariant(ctx) else Ui.mushafInk(ctx))
                gravity = Gravity.CENTER
                textDirection = View.TEXT_DIRECTION_RTL
                setPadding(0, 0, 0, Ui.dp(ctx, 8f))
            })
        }
        // The ayah number is the Uthmani face's own medallion: the digits alone, set in that face,
        // and the face closes its ring round them. The U+06DD the text carries is a ring of its own
        // and nothing else — the empty medallion that stood beside the real one — so it is taken
        // out here and the number is drawn at twice the size of the dhikr's own text.
        val numbered = android.text.SpannableStringBuilder(bodyText.replace("\u06DD", ""))
        val markFace = ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
        if (markFace != null) {
            for (hit in Regex("[\u0660-\u0669]+").findAll(numbered.toString())) {
                numbered.setSpan(
                    com.abobakerahmed.rafiq.ui.FaceSpan(markFace),
                    hit.range.first, hit.range.last + 1,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                numbered.setSpan(
                    android.text.style.RelativeSizeSpan(1.3f),
                    hit.range.first, hit.range.last + 1,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
        val body = TextView(ctx).apply {
            this.text = numbered
            // The chosen face is the dhikr's own: the app-wide pass must not overwrite it.
            tag = com.abobakerahmed.rafiq.ui.Fonts.KEEP_TAG
            typeface = face ?: ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
            textSize = 16f * (prefs.adhkarTextScale.coerceIn(50, 200) / 100f)
            setTextColor(if (done) Ui.onSurfaceVariant(ctx) else Ui.onSurface(ctx))
            setLineSpacing(Ui.dp(ctx, 2f).toFloat(), 1f)
            textDirection = View.TEXT_DIRECTION_RTL
            gravity = Gravity.CENTER
        }
        inner.addView(body)

        val footer = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(ctx, 3f), 0, 0)
        }
        val left = TimeFmt.digits((dhikr.repeat - count).coerceAtLeast(0).toString())
        footer.addView(TextView(ctx).apply {
            text = if (done) getString(R.string.adhkar_item_done) else getString(R.string.adhkar_remaining, left)
            textSize = 12f
            setTextColor(if (done) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx))
        })
        footer.addView(TextView(ctx).apply {
            text = Adhkar.title(ctx, dhikr)
            textSize = 11f
            setTextColor(Ui.onSurfaceVariant(ctx))
            gravity = Gravity.END
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 8f), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val favourite = favourites.contains(dhikr.id)
        footer.addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(ctx, 40f)
            setPadding(Ui.dp(ctx, 4f), 0, Ui.dp(ctx, 4f), 0)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                prefs.toggleAdhkarFavourite(dhikr.id)
                render()
            }
            addView(ImageView(ctx).apply {
                setImageResource(R.drawable.ic_star_solid)
                imageTintList = android.content.res.ColorStateList.valueOf(
                    if (favourite) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx)
                )
                alpha = if (favourite) 1f else 0.7f
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 17f), Ui.dp(ctx, 17f))
            })
            addView(TextView(ctx).apply {
                text = getString(R.string.adhkar_favourite)
                textSize = 11f
                setTextColor(if (favourite) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx))
                setPadding(Ui.dp(ctx, 5f), 0, 0, 0)
            })
        })
        inner.addView(footer)
        card.addView(inner)
        card.setOnClickListener {
            // It counts up to its number and stops there. Tapping a finished dhikr used to wrap it
            // back to zero, which read as the tap undoing the count; the long press still resets.
            val next = ((counts[dhikr.id] ?: 0) + 1).coerceAtMost(dhikr.repeat)
            counts[dhikr.id] = next
            prefs.setAdhkarProgress(group, todayKey(), counts)
            render()
        }
        card.setOnLongClickListener {
            counts[dhikr.id] = 0
            prefs.setAdhkarProgress(group, todayKey(), counts)
            render()
            true
        }
        return card
    }
}
