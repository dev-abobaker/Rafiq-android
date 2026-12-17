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
class QuranFragment : Fragment() {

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
                prefs.quranPage = position + 1
            }
        })
        computeMushafSize()
        val start = prefs.quranPage.coerceIn(1, pageCount)
        pager.setCurrentItem(start - 1, false)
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
            setTextColor(Ui.onSurface(ctx))
            setHintTextColor(Ui.onSurfaceVariant(ctx))
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 14f), Ui.dp(ctx, 16f), Ui.dp(ctx, 8f))
            textDirection = android.view.View.TEXT_DIRECTION_RTL
        }
        val results = android.widget.LinearLayout(ctx).apply { orientation = android.widget.LinearLayout.VERTICAL }
        val scroller = android.widget.ScrollView(ctx).apply { addView(results) }
        val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx)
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
                setTextColor(Ui.onSurface(ctx))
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
                results.addView(TextView(ctx).apply {
                    text = getString(R.string.quran_search_none)
                    textSize = 13f
                    setTextColor(Ui.onSurfaceVariant(ctx))
                    setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 14f), Ui.dp(ctx, 16f), Ui.dp(ctx, 14f))
                })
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
        if (mushafSizePx > 0f && mushafSizeFace == prefs.mushafFace && mushafSizeScale == prefs.mushafTextScale) return
        val dm = resources.displayMetrics
        val width = dm.widthPixels - Ui.dp(requireContext(), 52f)
        val height = (dm.heightPixels * 0.74f).toInt()
        val samples = listOf(2, 60, 150, 300, 450, 604).map { page -> buildPage(page).text }
        mushafSizeFace = prefs.mushafFace
        mushafSizeScale = prefs.mushafTextScale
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
        val rosette = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.amiri_quran)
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
            text.append("\uFD3F").append(com.abobakerahmed.rafiq.core.TimeFmt.digits(verse.ayah)).append("\uFD3E")
            if (rosette != null) {
                text.setSpan(
                    com.abobakerahmed.rafiq.ui.FaceSpan(rosette),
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
        if (verse.ayah == 1 && verse.surah != 1 && verse.surah != 9 && verse.surah == pageSurah) {
            val basmala = Quran.verse(requireContext(), 1, 1)
            if (verse.text.startsWith(basmala)) return verse.text.removePrefix(basmala).trim()
        }
        return verse.text
    }

    private fun showSurahList() {
        val names = Quran.surahs(requireContext()).map { s ->
            if (Dates.isArabic()) "${s.index}. ${s.nameAr}" else "${s.index}. ${s.nameTr}"
        }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext())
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
        MaterialAlertDialogBuilder(requireContext())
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
        MaterialAlertDialogBuilder(requireContext())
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

    /**
     * The mushaf size step as a percentage of the fitted page. The printed page keeps its fifteen
     * lines whatever the size, so a bigger step draws the page larger and lets it be dragged.
     */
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
        MaterialAlertDialogBuilder(ctx)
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
                    4 -> Unit
                    else -> clearSelection()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun askMarkKind() {
        val ctx = requireContext()
        val labels = markKindLabels()
        MaterialAlertDialogBuilder(ctx)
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
     * The surah's opening card. Its name sits above the card with a small gap under it, and the
     * card itself takes the chosen accent, with its text picking a colour that reads on it.
     */
    private fun surahCard(ctx: Context, surahIndex: Int, page: Int): View {
        val surah = Quran.surahs(ctx).firstOrNull { it.index == surahIndex }
        val accent = Ui.primary(ctx)
        val onAccent = onColor(accent)
        val soft = (onAccent and 0x00FFFFFF) or (0xCC shl 24)

        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 12f) }
        }
        wrap.addView(TextView(ctx).apply {
            text = Quran.surahName(ctx, surahIndex)
            typeface = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(accent)
            // The gap under the name, so it reads as a heading over the card.
            setPadding(0, 0, 0, Ui.dp(ctx, 8f))
        })

        val card = com.google.android.material.card.MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            radius = Ui.dp(ctx, 18f).toFloat()
            strokeWidth = 0
            setCardBackgroundColor(accent)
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
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(onAccent)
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
                textSize = 17f
                gravity = Gravity.CENTER
                setTextColor(onAccent)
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
        val popup = android.widget.PopupMenu(requireContext(), anchor)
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
            getString(R.string.mushaf_size_large),
            getString(R.string.mushaf_size_larger)
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_mushaf_font)
            .setSingleChoiceItems(options, prefs.mushafFont.coerceIn(0, 2)) { dialog, which ->
                prefs.mushafFont = which
                dialog.dismiss()
                rebuildPages()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickMushafFace() {
        val options = arrayOf(
            getString(R.string.mushaf_face_uthmani),
            getString(R.string.mushaf_face_app),
            getString(R.string.mushaf_face_device)
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_mushaf_face)
            .setSingleChoiceItems(options, prefs.mushafFace.coerceIn(0, 2)) { dialog, which ->
                prefs.mushafFace = which
                dialog.dismiss()
                rebuildPages()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** The large-font size, changed here instead of being sent to the settings screen. */
    private fun pickMushafSize() {
        if (prefs.mushafFont == 0) {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.size_mushaf)
                .setMessage(R.string.mushaf_size_page_note)
                .setPositiveButton(R.string.save, null)
                .show()
            return
        }
        val ctx = requireContext()
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 10f), Ui.dp(ctx, 20f), 0)
        }
        val value = TextView(ctx).apply {
            text = TimeFmt.digits(prefs.mushafTextScale.toString()) + "%"
            textSize = 14f
            setTextColor(Ui.primary(ctx))
        }
        column.addView(value)
        column.addView(android.widget.SeekBar(ctx).apply {
            max = 80
            progress = (prefs.mushafTextScale - 10).coerceIn(0, 190)
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                    value.text = TimeFmt.digits((100 + progress).toString()) + "%"
                }
                override fun onStartTrackingTouch(bar: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(bar: android.widget.SeekBar?) {}
            })
        })
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.size_mushaf)
            .setView(column)
            .setPositiveButton(R.string.save) { _, _ ->
                val bar = column.getChildAt(1) as android.widget.SeekBar
                prefs.mushafTextScale = 10 + bar.progress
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
        MaterialAlertDialogBuilder(ctx)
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
        pager.setCurrentItem(prefs.quranPage.coerceIn(1, pageCount) - 1, false)
    }

    private inner class PageAdapter : RecyclerView.Adapter<PageHolder>() {
        override fun getItemCount(): Int = pageCount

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
                    face = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.uthmanic_hafs)
                    ink = Ui.onSurface(ctx)
                    accent = Ui.primary(ctx)
                    muted = Ui.onSurfaceVariant(ctx)
                    outline = Ui.outline(ctx)
                    sizePercent = (prefs.mushafTextScale * sizeStep()) / 100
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
            // Larger font sizes reflow instead: one verse per line, scrollable.
            val verses = Quran.versesForPage(ctx, position + 1)
            val startRow = Quran.pageStarts(ctx).firstOrNull { it[0] == position + 1 }
            val startsSurah = startRow != null && startRow[2] == 1
            val scroll = ScrollView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                isFillViewport = true
                // The header card sits above the pager; the top inset keeps the surah card clear of it.
                clipToPadding = true
                setPadding(Ui.dp(ctx, 18f), Ui.dp(ctx, 14f), Ui.dp(ctx, 18f), Ui.dp(ctx, 8f))
            }
            val column = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            scroll.addView(column)
            if (startsSurah) {
                column.addView(surahCard(ctx, startRow!![1], position + 1))
            }
            // Large-font mode: the slider in the settings sets the size.
            val size = 20f * (prefs.mushafTextScale.coerceIn(10, 200) / 100f) * (sizeStep() / 100f)
            val rosette = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.amiri_quran)
            // The surah card already carries the basmala, so the first verse must not repeat it.
            val cardBasmala = if (startsSurah && startRow!![1] != 1 && startRow[1] != 9) Quran.verse(ctx, 1, 1) else ""
            for ((verseIndex, verse) in verses.withIndex()) {
                column.addView(TextView(ctx).apply {
                    val bodyText = if (verseIndex == 0) withoutBasmala(verse.text, cardBasmala) else verse.text
                    val line = android.text.SpannableStringBuilder(bodyText + " ")
                    val markFrom = line.length
                    line.append("\uFD3F" + com.abobakerahmed.rafiq.core.TimeFmt.digits(verse.ayah) + "\uFD3E")
                    if (rosette != null) {
                        line.setSpan(
                            com.abobakerahmed.rafiq.ui.FaceSpan(rosette),
                            markFrom, line.length,
                            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                    setText(line, android.widget.TextView.BufferType.SPANNABLE)
                    typeface = com.abobakerahmed.rafiq.ui.Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
                    textSize = size
                    setTextColor(Ui.onSurface(ctx))
                    setLineSpacing(Ui.dp(ctx, 9f).toFloat(), 1f)
                    setPadding(0, 0, 0, Ui.dp(ctx, 6f))
                    isClickable = true
                    setOnClickListener { startSelection(verse.surah, verse.ayah) }
                })
            }
            frame.addView(scroll)
        }
    }

    private class PageHolder(view: View) : RecyclerView.ViewHolder(view)
}
