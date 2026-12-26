package com.abobakerahmed.rafiq.ui.quran

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Dates
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.Quran
import com.abobakerahmed.rafiq.core.TimeFmt
import com.abobakerahmed.rafiq.core.Verse
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** The mushaf: 604 Madani pages, swipe to turn, tap an ayah to copy, share or bookmark it. */
class QuranFragment : Fragment(), com.abobakerahmed.rafiq.ui.PageRebuild {
    /** Builds this page again where it stands, from the resources as they are now. */
    override fun rebuildPage() {
        runCatching { onViewCreated(requireView(), null) }
    }


    private lateinit var prefs: Prefs
    private lateinit var pager: ViewPager2
    private lateinit var title: TextView
    private var pageCount = 604
    private var mushafSizePx = 0f
    private var mushafSizeFace = -1
    private var mushafSizeScale = 100

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_quran, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        prefs = Prefs(requireContext())
        pager = view.findViewById(R.id.quran_pager)

        pageCount = Quran.pageCount(requireContext())
        pager.adapter = PageAdapter()
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                // The two modes count different things, so the stored page follows whichever is
                // showing: switching modes then lands on the same place in the book.
                prefs.quranPage = if (prefs.mushafFont == 0) position + 1
                else Quran.pageOf(requireContext(), position + 1, 1)
            }
        })
        computeMushafSize()
        pager.setCurrentItem(startItem(), false)
        // The shared header band, with this page's own four controls as its trailing views.
        val head = view.findViewById<android.view.ViewGroup>(R.id.quran_header)
        head.removeAllViews()
        val ctx = requireContext()
        head.addView(com.abobakerahmed.rafiq.ui.Headers.build(
            ctx, R.string.tab_quran, R.drawable.ic_quran,
            trailing = listOf(
                com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_search) { showSearch() },
                com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_list) { showSurahList() },
                com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_parts) { showJuzList() },
                com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_bookmark) { showBookmarks() },
                com.abobakerahmed.rafiq.ui.Headers.control(ctx, R.drawable.ic_more) { showQuranMenu(it) }
            )
        ))
    }

    /** Strips the marks that differ between a typed word and the mushaf's own spelling. */
    /**
     * The ayah mark where it is part of the shaped text: the ornate ring with the number inside,
     * Eastern Arabic digits, in the order they are written. Both call sites go through here.
     *
     * Rendered and measured, not assumed: in a shaped run the digits already come out in order
     * (page 15 shows 100 and 101 as ١٠٠ and ١٠١), so reversing them prints ٠٠١, and without the
     * ring the face draws a bare number with no ornament at all — the ring is ours, not the
     * font's. So the ring stays for every number and the digits are never reversed.
     */
    private fun ayahMark(ayah: Int): String {
        // The mushaf's own medallion: the Uthmani face closes its ornate ring round the Hindi
        // digits on its own, which is exactly how the printed page draws every ayah number. The
        // bare U+06DD must not be sent in front of them: the face draws that as a ring of its own,
        // so the reflowed page carried two medallions per ayah, one of them empty. A three-digit
        // number the face consumes from the far end, so above 99 the digits are handed over
        // reversed and the medallion comes out reading the real number.
        // The face builds the medallion by consuming the digits from the far end, so they are
        // always handed over reversed: two digits came out reading ٣١ for 13 otherwise.
        // Indic, always: the face turns these digits into its own ayah medallion, which is the
        // mark he asked for in the free page. Latin digits drew a bare number instead.
        return com.abobakerahmed.rafiq.core.TimeFmt.hindi(ayah).reversed()
    }

    private fun plain(text: String): String = com.abobakerahmed.rafiq.core.Quran.plain(text)

    /**
     * Search for a phrase in the whole mushaf and open the page it sits on. It matches the Arabic
     * text with the marks ignored, so a word typed plainly finds the verse as it is written.
     */
    private fun showSearch() {
        val ctx = requireContext()
        val field = android.widget.EditText(ctx).apply {
            hint = getString(R.string.quran_search_hint)
            textSize = 15f
            setSingleLine()
            setTextColor(Ui.mushafInk(ctx))
            setHintTextColor(Ui.onSurfaceVariant(ctx))
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 14f), Ui.dp(ctx, 16f), Ui.dp(ctx, 8f))
            textDirection = android.view.View.TEXT_DIRECTION_RTL
        }
        val results = android.widget.LinearLayout(ctx).apply { orientation = android.widget.LinearLayout.VERTICAL }
        val scroller = android.widget.ScrollView(ctx).apply { addView(results) }
        val dialog = com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(R.string.quran_search_title)
            .setView(android.widget.LinearLayout(ctx).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                addView(field)
                addView(scroller)
            })
            .setNegativeButton(R.string.cancel, null)
            .create()

        fun addResult(verse: com.abobakerahmed.rafiq.core.Verse, body: String) {
            results.addView(TextView(ctx).apply {
                text = com.abobakerahmed.rafiq.core.Quran.surahName(ctx, verse.surah) + " · " +
                    com.abobakerahmed.rafiq.core.TimeFmt.digits(verse.ayah.toString()) + "\n" + body
                textSize = 13f
                setTextColor(Ui.mushafInk(ctx))
                textDirection = android.view.View.TEXT_DIRECTION_RTL
                setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 10f), Ui.dp(ctx, 16f), Ui.dp(ctx, 10f))
                isClickable = true
                setOnClickListener {
                    dialog.dismiss()
                    goTo(com.abobakerahmed.rafiq.core.Quran.pageOf(ctx, verse.surah, verse.ayah))
                }
            })
        }

        fun runSearch(query: String) {
            results.removeAllViews()
            val typed = query.trim()
            val needle = plain(typed)
            if (needle.isEmpty() || typed.length < 2) return
            val strictNeedle = com.abobakerahmed.rafiq.core.Quran.strict(typed)
            val needleLoose = com.abobakerahmed.rafiq.core.Quran.loose(needle)
            val verses = com.abobakerahmed.rafiq.core.Quran.verses(ctx)
            // Closest reading first: the word as typed with its alefs, then the same with the alefs
            // dropped (the rasm leaves them unwritten), then with the waw read as nothing (الصلوة
            // for الصلاة). The first reading that finds anything is the one shown, so a word typed
            // exactly never drags in the looser matches.
            var shown = 0
            for (tier in 0..2) {
                for (verse in verses) {
                    if (shown >= 60) break
                    val body = com.abobakerahmed.rafiq.core.Quran.verse(ctx, verse.surah, verse.ayah)
                    val hit = when (tier) {
                        0 -> com.abobakerahmed.rafiq.core.Quran.strict(body).contains(strictNeedle)
                        1 -> plain(body).contains(needle)
                        else -> com.abobakerahmed.rafiq.core.Quran.loose(plain(body)).contains(needleLoose)
                    }
                    if (!hit) continue
                    shown++
                    addResult(verse, body)
                }
                if (shown > 0) break
            }
            if (shown == 0) {
                // An empty search says so in a card of its own, centred and faded, like every
                // other empty list in the app.
                results.addView(Ui.emptyCard(ctx, getString(R.string.quran_search_none)))
            }
        }
        // Typing is searched after a short pause: every keystroke would otherwise walk the mushaf.
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var pending: Runnable? = null
        field.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val typed = s?.toString() ?: ""
                pending?.let { handler.removeCallbacks(it) }
                val next = Runnable { runSearch(typed) }
                pending = next
                handler.postDelayed(next, 220)
            }
        })
        dialog.show()
    }

    /** One type size for every page: fitted to the densest sampled pages, never per page. */
    private fun computeMushafSize() {
        if (mushafSizePx > 0f && mushafSizeFace == prefs.mushafFace && mushafSizeScale == activeScale()) return
        val dm = resources.displayMetrics
        val width = dm.widthPixels - Ui.dp(requireContext(), 52f)
        val height = (dm.heightPixels * 0.74f).toInt()
        val samples = listOf(2, 60, 150, 300, 450, 604).map { page -> buildPage(page).text }
        mushafSizeFace = prefs.mushafFace
        mushafSizeScale = activeScale()
        // The page always fits its box; the size control only takes it below the natural fit.
        val scale = 1f
        mushafSizePx = MushafPageView.fitSize(
            requireContext(), samples, width, height,
            com.abobakerahmed.rafiq.ui.Fonts.mushafFace(requireContext(), prefs.mushafFace, prefs.appFont)
        ) * scale
    }

    /**
     * One printed page, built surah by surah: the surah name and its basmala each take their own
     * centred line wherever the surah starts, at the top of the page or in the middle of it.
     */
    private data class BuiltPage(
        val text: android.text.SpannableStringBuilder,
        val ranges: List<IntArray>,
        val centre: List<MushafPageView.CentreLine>,
        val bands: List<MushafPageView.SurahBand>
    )

    private fun buildPage(page: Int): BuiltPage {
        val ctx = requireContext()
        val text = android.text.SpannableStringBuilder()
        val ranges = ArrayList<IntArray>()
        val rosette = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
        val basmala = Quran.verse(ctx, 1, 1)
        val centre = ArrayList<MushafPageView.CentreLine>()
        val bands = ArrayList<MushafPageView.SurahBand>()
        for (verse in Quran.versesForPage(ctx, page)) {
            if (verse.ayah == 1) {
                // A surah opens with its own card: two reserved lines carry the card, then the
                // basmala takes a centred line of its own.
                if (text.isNotEmpty()) text.append("\n")
                val bandOffset = text.length
                text.append(" ").append("\n")
                text.append(" ").append("\n")
                val surah = Quran.surahs(ctx).firstOrNull { it.index == verse.surah }
                bands.add(
                    MushafPageView.SurahBand(
                        offset = bandOffset,
                        name = Quran.surahName(ctx, verse.surah),
                        ayahCount = surah?.ayahs ?: 0,
                        number = verse.surah,
                        meccan = surah?.revelation?.startsWith("Mecc") ?: true,
                        juz = Quran.juzOf(ctx, page),
                        page = page
                    )
                )
                if (verse.surah != 1 && verse.surah != 9) {
                    centre.add(MushafPageView.CentreLine(text.length, basmala, false))
                    text.append(" ").append("\n")
                }
            }
            val from = text.length
            text.append(verseBody(verse, verse.surah))
            text.append(" ")
            val markFrom = text.length
            text.append(ayahMark(verse.ayah))
            if (rosette != null) {
                text.setSpan(
                    com.abobakerahmed.rafiq.ui.FaceSpan(rosette),
                    markFrom, text.length,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                // The medallion is the accent, as the printed page's is.
                text.setSpan(
                    android.text.style.ForegroundColorSpan(Ui.primary(ctx)),
                    markFrom, text.length,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            text.append(" ")
            ranges.add(intArrayOf(from, text.length - 1, verse.surah, verse.ayah))
        }
        return BuiltPage(text, ranges, centre, bands)
    }

    /** A surah's opening ayah without the basmala, which the page prints on its own line. */
    private fun verseBody(verse: com.abobakerahmed.rafiq.core.Verse, pageSurah: Int = -1): String {
        val raw = if (verse.ayah == 1 && verse.surah != 1 && verse.surah != 9 && verse.surah == pageSurah) {
            val basmala = Quran.verse(requireContext(), 1, 1)
            if (verse.text.startsWith(basmala)) verse.text.removePrefix(basmala).trim() else verse.text
        } else {
            verse.text
        }
        // The free page is drawn in whichever face he chose, and only the Uthmani face has the
        // Quran's own marks: in any other face a mark with no glyph comes out as a broken dot, so
        // the text is given the standard marks that face can draw. In the Uthmani face it is left
        // exactly as the mushaf writes it.
        // The Hafs face needs its two substitutions; any other face takes the text as stored.
        return if (com.abobakerahmed.rafiq.ui.Fonts.isUthmaniFace(requireContext(), prefs.mushafFace))
            com.abobakerahmed.rafiq.core.ArabicText.forHafs(raw) else raw
    }

    private fun showSurahList() {
        val names = Quran.surahs(requireContext()).map { s ->
            if (Dates.isArabic()) "${s.index}. ${s.nameAr}" else "${s.index}. ${s.nameTr}"
        }.toTypedArray()
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.quran_surahs)
            .setItems(names) { _, which ->
                val surah = Quran.surahs(requireContext())[which]
                goTo(Quran.pageOf(requireContext(), surah.index, 1))
            }
            .show()
    }

    private fun showJuzList() {
        val names = Quran.juzs(requireContext()).map { j ->
            getString(R.string.quran_juz_label, TimeFmt.digits(j.index)) + " — " + Quran.surahName(requireContext(), j.surah)
        }.toTypedArray()
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.quran_juz)
            .setItems(names) { _, which ->
                val juz = Quran.juzs(requireContext())[which]
                goTo(Quran.pageOf(requireContext(), juz.surah, juz.ayah))
            }
            .show()
    }

    private fun showBookmarks() {
        val marks = prefs.quranMarks()
        if (marks.isEmpty()) {
            Toast.makeText(requireContext(), getString(R.string.quran_no_bookmarks), Toast.LENGTH_SHORT).show()
            return
        }
        val keys = marks.keys.toList()
        val kinds = markKindLabels()
        val labels = keys.map { key ->
            val parts = key.split(":")
            val ref = getString(
                R.string.quran_ayah_ref,
                Quran.surahName(requireContext(), parts[0].toInt()),
                TimeFmt.digits(parts[1].toInt())
            )
            ref + " · " + kinds.getOrElse(marks[key] ?: 0) { kinds[0] }
        }.toTypedArray()
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.quran_bookmarks)
            .setItems(labels) { _, which ->
                val parts = keys[which].split(":")
                goTo(Quran.pageOf(requireContext(), parts[0].toInt(), parts[1].toInt()))
            }
            .show()
    }

    private fun goTo(page: Int) {
        pager.setCurrentItem((page - 1).coerceIn(0, pageCount - 1), false)
    }

    private var selSurah = -1
    private var selFrom = -1
    private var selTo = -1
    private var pageView: MushafPageView? = null
    private var printView: com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView? = null

    private fun markKindLabels(): List<String> = listOf(
        R.string.mark_memorisation,
        R.string.mark_reading,
        R.string.mark_wird,
        R.string.mark_study,
        R.string.mark_review,
        R.string.mark_tafsir,
        R.string.mark_other
    ).map { getString(it) }

    private var wordMode: android.view.ActionMode? = null

    /** The copy action for a word selection on the printed page. */
    private fun startWordActionMode(
        text: String,
        printed: com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView
    ) {
        if (wordMode != null) return
        wordMode = requireActivity().startActionMode(object : android.view.ActionMode.Callback {
            override fun onCreateActionMode(mode: android.view.ActionMode?, menu: android.view.Menu?): Boolean {
                menu?.add(0, 1, 0, R.string.copy_text)
                    ?.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
                menu?.add(0, 2, 1, R.string.select_all_text)
                return true
            }

            override fun onPrepareActionMode(mode: android.view.ActionMode?, menu: android.view.Menu?) = false

            override fun onActionItemClicked(mode: android.view.ActionMode?, item: android.view.MenuItem?): Boolean {
                return when (item?.itemId) {
                    1 -> {
                        copyToClipboard(printed.selectedText())
                        mode?.finish()
                        true
                    }
                    2 -> {
                        printed.selectAll()
                        true
                    }
                    else -> false
                }
            }

            override fun onDestroyActionMode(mode: android.view.ActionMode?) {
                wordMode = null
                printed.clearSelection()
            }
        })
    }

    private fun copyToClipboard(text: String) {
        if (text.isEmpty()) return
        val cm = requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE)
            as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("Rafiq", text))
        android.widget.Toast.makeText(
            requireContext(), R.string.copied_text, android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    private fun startSelection(surah: Int, ayah: Int) {
        selSurah = surah
        selFrom = ayah
        selTo = ayah
        refreshSelection()
        showSelectionActions()
    }

    private fun extendSelection(surah: Int, ayah: Int) {
        if (selSurah != surah) {
            startSelection(surah, ayah)
            return
        }
        selTo = ayah
        refreshSelection()
        showSelectionActions()
    }

    private fun clearSelection() {
        selSurah = -1
        selFrom = -1
        selTo = -1
        refreshSelection()
    }

    private fun refreshSelection() {
        pageView?.let {
            it.selSurah = selSurah
            it.selFrom = selFrom
            it.selTo = selTo
            it.invalidate()
        }
        printView?.let {
            it.selSurah = selSurah
            it.selFrom = selFrom
            it.selTo = selTo
            it.invalidate()
        }
    }

    /** The one size scale the settings screen and this screen share: 50% to 200% by tens. */
    /**
     * The size of the mode that is on screen. The printed page and the free page each keep their
     * own number: a zoom set in one mode must never stretch the other.
     */
    private fun activeScale(): Int =
        if (prefs.mushafFont == 0) prefs.mushafPrintScale else prefs.mushafTextScale

    private fun setActiveScale(value: Int) {
        if (prefs.mushafFont == 0) prefs.mushafPrintScale = value else prefs.mushafTextScale = value
    }

    private fun mushafSizePercent(): Int =
        (activeScale().coerceIn(SIZE_MIN, SIZE_MAX) / SIZE_STEP) * SIZE_STEP

    /**
     * The mushaf size step as a percentage of the fitted page. The printed page keeps its fifteen
     * lines whatever the size, so a bigger step draws the page larger and lets it be dragged.
     */
    private companion object {
        const val SIZE_MIN = 50
        const val SIZE_MAX = 200
        // His rule: every size control moves by five, the same as the rest of the app.
        const val SIZE_STEP = 5
    }

    private fun sizeStep(): Int = when (prefs.mushafFont) {
        1 -> 120
        2 -> 145
        else -> 100
    }

    private fun selectionLow() = minOf(selFrom, selTo)
    private fun selectionHigh() = maxOf(selFrom, selTo)
    private fun selectionCount() = if (selFrom < 0) 0 else selectionHigh() - selectionLow() + 1

    private fun selectedText(): String {
        val ctx = requireContext()
        return (selectionLow()..selectionHigh()).joinToString(" ") { Quran.verse(ctx, selSurah, it) }
    }

    private fun selectedReference(): String = getString(
        R.string.quran_ayah_ref,
        Quran.surahName(requireContext(), selSurah),
        TimeFmt.digits(selectionLow())
    )

    /** Long press starts a selection; the sheet then acts on one ayah or on the whole run. */
    private fun showSelectionActions() {
        val ctx = requireContext()
        // The title names the run, so it is clear exactly what the actions will act on.
        val title = if (selectionCount() <= 1) selectedReference()
        else getString(
            R.string.quran_selected_range_fmt,
            Quran.surahName(requireContext(), selSurah),
            TimeFmt.digits(selectionLow()),
            TimeFmt.digits(selectionHigh()),
            TimeFmt.digits(selectionCount())
        )
        val actions = arrayOf(
            getString(R.string.quran_copy),
            getString(R.string.quran_share),
            getString(R.string.quran_tafsir),
            getString(R.string.quran_bookmark_action),
            getString(R.string.quran_select_more),
            getString(R.string.quran_clear_selection)
        )
        com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(title)
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("quran", selectedText()))
                        Toast.makeText(ctx, R.string.quran_copy, Toast.LENGTH_SHORT).show()
                        clearSelection()
                    }
                    1 -> {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, selectedText() + "\n\n" + selectedReference())
                        }
                        startActivity(Intent.createChooser(send, getString(R.string.quran_share)))
                        clearSelection()
                    }
                    2 -> {
                        // The tafsir inside the app: Al-Muyassar offline, As-Saadi one tap away.
                        startActivity(
                            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.intent(ctx, selSurah, selectionLow())
                        )
                        clearSelection()
                    }
                    3 -> askMarkKind()
                    4 -> pickSelectionEnd()
                    else -> clearSelection()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /**
     * «تحديد حتى آية أخرى»: the other end of the range. It used to do nothing at all, so the range
     * could never be extended and copy or share always carried one ayah. Now it lists the ayahs of
     * the surah from the first one, and the run he picks becomes the selection the sheet acts on.
     */
    private fun pickSelectionEnd() {
        val ctx = requireContext()
        val last = Quran.verses(ctx).count { it.surah == selSurah }
        val from = selectionLow()
        val others = (1..last).filter { it != from }
        if (others.isEmpty()) return
        val labels = others.map { n ->
            val preview = Quran.verse(ctx, selSurah, n).take(30)
            TimeFmt.digits(n.toString()) + "  ·  " + preview
        }.toTypedArray()
        com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(getString(R.string.quran_select_more))
            .setItems(labels) { _, which ->
                selTo = others[which]
                showSelectionActions()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun askMarkKind() {
        val ctx = requireContext()
        val labels = markKindLabels()
        com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(R.string.quran_bookmark_kind)
            .setItems(labels.toTypedArray()) { _, which ->
                prefs.setQuranMark(selSurah.toString() + ":" + selectionLow(), which)
                Toast.makeText(ctx, R.string.quran_bookmark_add, Toast.LENGTH_SHORT).show()
                clearSelection()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /**
     * The surah's opening card. Its name sits above the card with a small gap under it. The card
     * itself is the same pure charcoal as every other card: the accent belongs to its name, its
     * border and its marks, never to the surface behind them.
     */
    private fun surahCard(ctx: Context, surahIndex: Int, page: Int): View {
        val surah = Quran.surahs(ctx).firstOrNull { it.index == surahIndex }
        val accent = Ui.primary(ctx)
        val soft = Ui.onSurfaceVariant(ctx)
        val onAccent = onColor(accent)

        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 12f) }
        }
        wrap.addView(TextView(ctx).apply {
            text = Quran.surahName(ctx, surahIndex)
            typeface = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
            tag = com.abobakerahmed.rafiq.ui.Fonts.KEEP_TAG
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(accent)
            // The gap under the name, so it reads as a heading over the card.
            setPadding(0, 0, 0, Ui.dp(ctx, 8f))
        })

        // In the dark theme the card stays pure charcoal, with the accent on its border and its
        // figures; in the light theme it keeps the accent fill it always had.
        val surface = Ui.color(ctx, com.google.android.material.R.attr.colorSurface)
        val lightTheme = (0.299 * android.graphics.Color.red(surface) +
            0.587 * android.graphics.Color.green(surface) +
            0.114 * android.graphics.Color.blue(surface)) > 160
        val card = com.google.android.material.card.MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            radius = Ui.dp(ctx, 18f).toFloat()
            strokeWidth = if (lightTheme) 0 else Ui.dp(ctx, 1f)
            strokeColor = accent
            setCardBackgroundColor(
                if (lightTheme) accent else Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer)
            )
            cardElevation = 0f
        }
        val inner = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 10f), Ui.dp(ctx, 14f), Ui.dp(ctx, 10f))
        }
        fun detail(text: String, weight: Float = 0f) = TextView(ctx).apply {
            this.text = text
            textSize = 12.5f
            setTextColor(soft)
            if (weight > 0f) layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
        }
        val place = getString(
            if (surah?.revelation?.startsWith("Mecc") ?: true) R.string.revelation_meccan else R.string.revelation_medinan
        )
        val row1 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row1.addView(detail(getString(R.string.quran_card_ayahs, TimeFmt.digits((surah?.ayahs ?: 0).toString()))))
        row1.addView(TextView(ctx).apply {
            // The ayah count and the surah number are the card's figures, so they are set larger
            // and heavier than the labels around them.
            text = TimeFmt.digits(surahIndex.toString())
            typeface = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
            tag = com.abobakerahmed.rafiq.ui.Fonts.KEEP_TAG
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(if (lightTheme) onColor(accent) else accent)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row1.addView(detail(place))
        inner.addView(row1)

        val row2 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(ctx, 6f), 0, 0)
        }
        row2.addView(detail(getString(R.string.quran_card_juz, TimeFmt.digits(Quran.juzOf(ctx, page).toString())), 1f))
        row2.addView(detail(getString(R.string.quran_card_page, TimeFmt.digits(page.toString()))))
        inner.addView(row2)

        if (surahIndex != 1 && surahIndex != 9) {
            inner.addView(TextView(ctx).apply {
                text = Quran.basmala(ctx)
                typeface = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
                tag = com.abobakerahmed.rafiq.ui.Fonts.KEEP_TAG
                textSize = 17f
                gravity = Gravity.CENTER
                setTextColor(if (lightTheme) onColor(accent) else Ui.onSurface(ctx))
                setPadding(0, Ui.dp(ctx, 8f), 0, 0)
            })
        }
        card.addView(inner)
        wrap.addView(card)
        return wrap
    }

    /** Dark ink on a light accent and light ink on a dark one, so the card's text always reads. */
    private fun onColor(color: Int): Int {
        val r = (color shr 16 and 0xFF) / 255f
        val g = (color shr 8 and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
        return if (luma > 0.62f) 0xFF1B1B1B.toInt() else 0xFFFFFBF5.toInt()
    }

    /** Drops a leading basmala from a verse, when it carries one. */
    private fun withoutBasmala(text: String, basmala: String): String =
        Quran.afterPrefix(text, basmala) ?: text

    /** The three-dot menu: the mushaf's own display choices and the app's settings. */
    private fun showQuranMenu(anchor: View) {
        val popup = com.abobakerahmed.rafiq.ui.Dialogs.menu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, getString(R.string.settings_mushaf_font))
        popup.menu.add(0, 2, 1, getString(R.string.settings_mushaf_face))
        popup.menu.add(0, 3, 2, getString(R.string.size_mushaf))
        popup.menu.add(0, 4, 3, getString(R.string.quran_jump_page))
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> pickMushafMode()
                2 -> pickMushafFace()
                3 -> pickMushafSize()
                else -> pickPage()
            }
            true
        }
        popup.show()
    }

    private fun pickMushafMode() {
        val options = arrayOf(
            getString(R.string.mushaf_size_page),
            getString(R.string.mushaf_size_large)
        )
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.settings_mushaf_font)
            .setSingleChoiceItems(options, prefs.mushafFont.coerceIn(0, 1)) { dialog, which ->
                prefs.mushafFont = which
                dialog.dismiss()
                rebuildPages()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** The font file he picks becomes the mushaf's face, exactly as it does from the settings page. */
    private val pickFontFile = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val path = com.abobakerahmed.rafiq.ui.Fonts.importFont(requireContext(), uri)
        if (path == null) {
            android.widget.Toast.makeText(
                requireContext(), getString(R.string.font_file_failed), android.widget.Toast.LENGTH_LONG
            ).show()
            return@registerForActivityResult
        }
        prefs.fontFile = path
        prefs.mushafFace = com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE
        android.widget.Toast.makeText(
            requireContext(), getString(R.string.font_file_ok), android.widget.Toast.LENGTH_SHORT
        ).show()
        rebuildPages()
    }

    private fun pickMushafFace() {
        // The one face list the app has. This dialog used to carry its own three names and store
        // the row's position as the choice, so the tick sat on one face while a different one was
        // stored, and two of the five faces could not be reached from here at all.
        val values = com.abobakerahmed.rafiq.ui.Fonts.values()
        val options = com.abobakerahmed.rafiq.ui.Fonts.choices(requireContext()).toTypedArray()
        val current = values.indexOf(prefs.mushafFace).coerceAtLeast(0)
        com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
            .setTitle(R.string.settings_mushaf_face)
            .setSingleChoiceItems(options, current) { dialog, which ->
                dialog.dismiss()
                val chosen = values[which.coerceIn(0, values.lastIndex)]
                if (chosen == com.abobakerahmed.rafiq.ui.Fonts.FONT_FILE) {
                    // «تحميل خط محلي» used to store the choice and nothing else: no picker opened,
                    // so the face never arrived. It opens the phone's file chooser here.
                    pickFontFile.launch(arrayOf("*/*"))
                    return@setSingleChoiceItems
                }
                prefs.mushafFace = chosen
                rebuildPages()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /**
     * The size applied to the page that is on screen, without rebuilding anything: the printed
     * page takes a new size and redraws itself, and the reflowed page is laid out again.
     */
    private fun applySizeNow(percent: Int) {
        val drawn = (percent * sizeStep()) / 100
        printView?.let {
            it.sizePercent = drawn
            it.invalidate()
        }
        val pagerRoot = pager.getChildAt(0) as? android.view.ViewGroup ?: return
        val column = (pagerRoot.getChildAt(0) as? android.view.ViewGroup) ?: pagerRoot
        fun walk(v: android.view.View) {
            if (v is android.widget.TextView && v.tag == com.abobakerahmed.rafiq.ui.Fonts.KEEP_TAG) {
                v.textSize = 20f * (percent / 100f) * (sizeStep() / 100f)
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(column)
    }

    /**
     * The large-font size, changed here instead of being sent to the settings screen.
     *
     * The row is the settings screen's own (SizeRow), so the bar, the minus and the plus behave
     * exactly like the option there. It used to carry its own bar and divided the bar's progress by
     * the step a second time, so a drag could only ever produce 50% or 60%: the bar rose while the
     * page shrank, and the value stored in settings never reached the page.
     */
    private fun pickMushafSize() {
        if (prefs.mushafFont == 0) {
            com.abobakerahmed.rafiq.ui.Dialogs.builder(requireContext())
                .setTitle(R.string.size_mushaf)
                .setMessage(R.string.mushaf_size_page_note)
                .setPositiveButton(R.string.save, null)
                .show()
            return
        }
        val ctx = requireContext()
        var chosen = mushafSizePercent()
        val row = com.abobakerahmed.rafiq.ui.SizeRow.build(
            ctx, null, chosen, SIZE_MIN, SIZE_MAX, SIZE_STEP
        ) { percent ->
            chosen = percent
            // The page follows the row as it moves, the way the app's own face does: the printed
            // page takes its new size and redraws, and the reflowed page is laid out again.
            applySizeNow(percent)
        }
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(ctx, 6f), 0, 0)
            addView(row)
        }
        com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(R.string.size_mushaf)
            .setView(column)
            .setPositiveButton(R.string.save) { _, _ ->
                setActiveScale(chosen)
                rebuildPages()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Straight to a page number, without leaving the mushaf. */
    private fun pickPage() {
        val ctx = requireContext()
        val input = android.widget.EditText(ctx).apply {
            hint = getString(R.string.quran_page_hint)
            setSingleLine()
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(TimeFmt.digits((prefs.quranPage).toString()))
        }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 8f), Ui.dp(ctx, 20f), 0)
            addView(input)
        }
        com.abobakerahmed.rafiq.ui.Dialogs.builder(ctx)
            .setTitle(R.string.quran_jump_page)
            .setView(box)
            .setPositiveButton(R.string.save) { _, _ ->
                val page = input.text.toString().filter { it.isDigit() }.toIntOrNull() ?: return@setPositiveButton
                val target = page.coerceIn(1, 604)
                prefs.quranPage = target
                pager.setCurrentItem(target - 1, false)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun rebuildPages() {
        mushafSizePx = 0f
        computeMushafSize()
        pager.adapter = PageAdapter()
        pager.setCurrentItem(startItem(), false)
    }

    /** The item the pager opens on: a page of the print, or the surah that page falls in. */
    private fun startItem(): Int {
        val page = prefs.quranPage.coerceIn(1, pageCount)
        if (prefs.mushafFont == 0) return page - 1
        val surah = Quran.versesForPage(requireContext(), page).firstOrNull()?.surah ?: 1
        return (surah - 1).coerceAtLeast(0)
    }

    /** Whether the phone is showing the three-button navigation bar rather than gestures. */
    private fun threeButtonNav(ctx: android.content.Context): Boolean {
        val decor = runCatching { requireActivity().window.decorView }.getOrNull() ?: return false
        val insets = androidx.core.view.ViewCompat.getRootWindowInsets(decor) ?: return false
        val bottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom
        val dp = bottom / ctx.resources.displayMetrics.density
        // The three-button bar stands about 48 dp tall; the gesture handle leaves nothing there.
        return dp >= 36f
    }

    private inner class PageAdapter : RecyclerView.Adapter<PageHolder>() {
        // A page of the print is a page; a page of the free mode is a whole surah.
        override fun getItemCount(): Int =
            if (prefs.mushafFont == 0) pageCount else Quran.surahs(requireContext()).size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder {
            val frame = android.widget.FrameLayout(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            }
            return PageHolder(frame)
        }

        override fun onBindViewHolder(holder: PageHolder, position: Int) {
            val ctx = holder.itemView.context
            val frame = holder.itemView as android.widget.FrameLayout
            frame.removeAllViews()
            if (prefs.mushafFont == 0) {
                // The printed page itself: the print's fifteen lines, scaled whole, never reflowed.
                val printed = com.abobakerahmed.rafiq.ui.quran.MushafPrintPageView(ctx).apply {
                    tag = com.abobakerahmed.rafiq.ui.Fonts.KEEP_TAG
                    // The face he chose in the settings, the same one the reflowing pages use.
                    face = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
                    // The chip is the app font in this mode too, as in the free one.
                    chipFace = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, prefs.appFont)
                    ink = Ui.mushafInk(ctx)
                    accent = Ui.primary(ctx)
                    muted = Ui.onSurfaceVariant(ctx)
                    outline = Ui.outline(ctx)
                    sizePercent = (mushafSizePercent() * sizeStep()) / 100
                    // The tenth of extra height is given up while a three-button navigation bar is
                    // on screen: the bar takes that room, and the last line was being cut behind
                    // the tab bar. On gestures the tenth stays.
                    tallerFactor = if (threeButtonNav(ctx)) 1f else 1.10f
                    pageNumber = position + 1
                    selSurah = selSurah
                    selFrom = selFrom
                    selTo = selTo
                    // A tap opens the ayah's tafsir; a long press selects it, as the reflowing page does.
                    onAyahTap = { surah, ayah ->
                        if (selSurah > 0) extendSelection(surah, ayah)
                        else startActivity(
                            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.intent(ctx, surah, ayah)
                        )
                    }
                    onAyahLongPress = { surah, ayah -> startSelection(surah, ayah) }
                    // A long press on the page itself selects words and offers copy, the way a
                    // text editor does; dragging the finger extends the selection.
                    onWordSelection = { text -> printView?.let { startWordActionMode(text, it) } }
                    onSelectionCleared = { wordMode?.finish(); wordMode = null }
                }
                printView = printed
                frame.addView(printed, android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                ))
                return
            }

            printView = null
            // The free mode: one whole surah on a page, scrolled up and down inside it, with a
            // swipe sideways to the surah before or after. The printed page's own head, surah
            // band and foot are drawn round it, so the two modes read as one book.
            val surahIndex = position + 1
            val entry = Quran.surahs(ctx).firstOrNull { it.index == surahIndex }
            val verses = Quran.verses(ctx).filter { it.surah == surahIndex }
            val scroll = ScrollView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                isFillViewport = true
                clipToPadding = true
                setPadding(Ui.dp(ctx, 18f), Ui.dp(ctx, 14f), Ui.dp(ctx, 18f), Ui.dp(ctx, 8f))
            }
            val column = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            scroll.addView(column)
            // One face for all three chips, in both modes: the app's own font, exactly as the
            // printed page sets its chips. The mushaf face was turning the chip's numbers into its
            // own medallion glyphs and setting the chip in a different type from the print's.
            val stripFace = com.abobakerahmed.rafiq.ui.Fonts.appFace(ctx, prefs.appFont)
            // The face the reader chose for the mushaf text: the basmala follows it, as the ayat do.
            val mushafFace = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
            val firstPage = Quran.pageOf(ctx, surahIndex, 1)
            // Item 1: the header carries the surah number and the juz in Latin, whatever the
            // numbering setting says; every other number in the mushaf follows the setting.
            val juzText = Quran.juzOf(ctx, firstPage).toString()
            // The head: the surah in the right panel, its juz in the left, exactly as printed.
            column.addView(MushafStrip(ctx).apply {
                tint = Ui.onSurface(ctx)
                face = stripFace
                head(
                    surahIndex.toString() + " - " + Quran.surahName(ctx, surahIndex),
                    getString(R.string.mushaf_juz_number, juzText)
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = Ui.dp(ctx, 6f) }
            })
            // The band that opens the surah, with its four small panels.
            column.addView(MushafStrip(ctx).apply {
                // The chip keeps the accent, as he drew it; the ayah numbers take the same accent
                // below, so the two are one colour and it is the accent, not the text ink.
                tint = Ui.primary(ctx)
                face = stripFace
                band(
                    Quran.surahName(ctx, surahIndex),
                    com.abobakerahmed.rafiq.core.TimeFmt.digits((entry?.ayahs ?: verses.size).toString()),
                    getString(
                        if (entry?.revelation?.startsWith("Mecc") ?: true) R.string.revelation_meccan
                        else R.string.revelation_medinan
                    )
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = Ui.dp(ctx, 4f); bottomMargin = Ui.dp(ctx, 4f) }
            })
            // The basmala, on its own line under the band, as the print gives it — in the face the
            // reader chose for the mushaf, the same one the ayat under it are set in. It used to
            // fall back to the app font, which made it the only line on the page in another face.
            if (surahIndex != 1 && surahIndex != 9) {
                column.addView(TextView(ctx).apply {
                    text = Quran.basmala(ctx)
                    typeface = mushafFace
                    textSize = 17f
                    tag = com.abobakerahmed.rafiq.ui.Fonts.KEEP_TAG
                    gravity = Gravity.CENTER
                    setTextColor(Ui.mushafInk(ctx))
                    setPadding(0, Ui.dp(ctx, 8f), 0, Ui.dp(ctx, 4f))
                })
            }
            // The basmala is already drawn above, so the first verse must not repeat it.
            val cardBasmala = if (surahIndex != 1 && surahIndex != 9) Quran.verse(ctx, 1, 1) else ""
            // The size the settings and the mushaf's own menu both write.
            val size = 20f * (mushafSizePercent() / 100f) * (sizeStep() / 100f)
            val rosette = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
            for ((verseIndex, verse) in verses.withIndex()) {
                column.addView(TextView(ctx).apply {
                    val rawBody = if (verseIndex == 0) withoutBasmala(verse.text, cardBasmala) else verse.text
                    // The reflowed page reads the verse file directly instead of going through
                    // verseBody, so the face's own marks are settled here as well: the file's
                    // sukoon and its Arabic comma are the two characters the Uthmani face draws
                    // as a dashed circle.
                    // The Hafs face needs its two substitutions; any other face takes it as stored.
                    val bodyText = if (com.abobakerahmed.rafiq.ui.Fonts.isUthmaniFace(ctx, prefs.mushafFace))
                        com.abobakerahmed.rafiq.core.ArabicText.forHafs(rawBody) else rawBody
                    val line = android.text.SpannableStringBuilder(bodyText + " ")
                    val markFrom = line.length
                    line.append(ayahMark(verse.ayah))
                    if (rosette != null) {
                        line.setSpan(
                            com.abobakerahmed.rafiq.ui.FaceSpan(rosette),
                            markFrom, line.length,
                            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                        line.setSpan(
                            android.text.style.ForegroundColorSpan(Ui.primary(ctx)),
                            markFrom, line.length,
                            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                    // The hizb and sajda marks take the accent, as the ayah medallions do.
                    val markInk = Ui.accentThemed(ctx, prefs.accent)
                    for (i in 0 until line.length) {
                        if (line[i] == '\u06DE' || line[i] == '\u06E9') {
                            line.setSpan(
                                android.text.style.ForegroundColorSpan(markInk),
                                i, i + 1,
                                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                            )
                        }
                    }
                    setText(line, android.widget.TextView.BufferType.SPANNABLE)
                    typeface = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
                    textSize = size
                    tag = com.abobakerahmed.rafiq.ui.Fonts.KEEP_TAG
                    setTextColor(Ui.mushafInk(ctx))
                    // The free page stands a tenth taller too, its width untouched: the same
                    // growth the printed page got, spent on the space between the lines.
                    setLineSpacing(Ui.dp(ctx, 9f).toFloat(), 1.16f)
                    setPadding(0, 0, 0, Ui.dp(ctx, 6f))
                    isClickable = true
                    // A tap opens the ayah's tafsir here too, exactly as on the printed page; a
                    // long press still starts a selection, so nothing the reader had is lost.
                    setOnClickListener {
                        startActivity(
                            com.abobakerahmed.rafiq.ui.tafsir.TafsirActivity.intent(ctx, verse.surah, verse.ayah)
                        )
                    }
                    setOnLongClickListener {
                        startSelection(verse.surah, verse.ayah)
                        true
                    }
                })
            }
            // The foot of the page, with the surah's own number in its centre panel.
            column.addView(MushafStrip(ctx).apply {
                tint = Ui.onSurface(ctx)
                face = stripFace
                foot(surahIndex.toString())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = Ui.dp(ctx, 8f) }
            })
            frame.addView(scroll)
        }
    }

    private class PageHolder(view: View) : RecyclerView.ViewHolder(view)
}
