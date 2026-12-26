package com.abobakerahmed.rafiq.ui.tafsir

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.core.Prefs
import com.abobakerahmed.rafiq.core.Quran
import com.abobakerahmed.rafiq.core.TimeFmt
import com.abobakerahmed.rafiq.ui.BaseActivity
import com.abobakerahmed.rafiq.ui.Fonts
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.card.MaterialCardView
import org.json.JSONArray
import java.io.File

/**
 * The offline tafsir of one ayah: Al-Muyassar inside the app, As-Saadi one tap away.
 *
 * The page has two fixed parts: the header — «التفسير», the sura and the ayah's place in it, with
 * the two sources under it — and the ayah's own navigation is left to the reader's scroll. Only the
 * header is pinned; the ayah, the copy and share buttons and the tafsir itself scroll beneath it.
 */
class TafsirActivity : BaseActivity() {

    enum class Source(val asset: String, val titleRes: Int, val authorRes: Int) {
        MUYASSAR("ar-tafsir-muyassar", R.string.tafsir_muyassar, R.string.tafsir_author_muyassar),
        SAADI("ar-tafseer-al-saddi", R.string.tafsir_saadi, R.string.tafsir_author_saadi)
    }

    companion object {
        private const val EXTRA_SURAH = "surah"
        private const val EXTRA_AYAH = "ayah"

        /** The test harness points this at a folder of the same files instead of the assets. */
        var dirOverride: File? = null

        fun intent(context: Context, surah: Int, ayah: Int): Intent =
            Intent(context, TafsirActivity::class.java).putExtra(EXTRA_SURAH, surah).putExtra(EXTRA_AYAH, ayah)

        fun text(context: Context, source: Source, surah: Int, ayah: Int): String {
            val raw = dirOverride?.let { File(File(it, source.asset), "$surah.json").readText() }
                ?: context.assets.open("tafsir/${source.asset}/$surah.json").bufferedReader().use { it.readText() }
            // Two shapes, both read here: the packed form the app ships (two parallel arrays, the
            // ayah numbers and their texts) and the older array of objects, so a file from an older
            // build or a test folder still reads.
            val trimmed = raw.trimStart()
            if (trimmed.startsWith("{")) {
                val root = org.json.JSONObject(trimmed)
                val numbers = root.optJSONArray("a") ?: return ""
                val texts = root.optJSONArray("t") ?: return ""
                for (i in 0 until numbers.length()) {
                    if (numbers.optInt(i) == ayah) return texts.optString(i).trim()
                }
                return ""
            }
            val arr = JSONArray(trimmed)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optInt("ayah") == ayah) return o.optString("text").trim()
            }
            return ""
        }
    }

    private var surah = 1
    private var ayah = 1
    private var source = Source.MUYASSAR
    private lateinit var prefs: Prefs

    /** The pinned header, the scrolling body, and the pinned foot with the two neighbouring ayahs. */
    private lateinit var headerHost: LinearLayout
    private lateinit var holder: LinearLayout
    private lateinit var footerHost: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        surah = intent.getIntExtra(EXTRA_SURAH, 1)
        ayah = intent.getIntExtra(EXTRA_AYAH, 1)
        val ctx = this
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.color(ctx, android.R.attr.colorBackground))
            val h = Ui.dp(ctx, 8f)
            setPadding(h, Ui.dp(ctx, 8f), h, Ui.dp(ctx, 6f))
        }
        headerHost = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        root.addView(headerHost)
        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        holder = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(holder)
        root.addView(scroll)
        footerHost = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(ctx, 6f), 0, 0)
        }
        root.addView(footerHost)
        setContentView(root)
        render()
    }

    private fun card(spaceBelow: Int = 8): MaterialCardView {
        val ctx = this
        return MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, spaceBelow.toFloat()) }
            setCardBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer))
            radius = Ui.dp(ctx, 18f).toFloat()
            strokeWidth = Ui.dp(ctx, 1f)
            strokeColor = Ui.outline(ctx)
            cardElevation = 0f
        }
    }

    private fun column(horizontal: Float = 12f, vertical: Float = 10f): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(
            Ui.dp(this@TafsirActivity, horizontal), Ui.dp(this@TafsirActivity, vertical),
            Ui.dp(this@TafsirActivity, horizontal), Ui.dp(this@TafsirActivity, vertical)
        )
    }

    private fun label(text: String, size: Float, color: Int, font: Int = R.font.readex_pro) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        typeface = ResourcesCompat.getFont(this@TafsirActivity, font)
    }

    /** A thin line between two things that sit side by side. */
    private fun verticalLine(height: Int = 18): android.view.View = android.view.View(this).apply {
        setBackgroundColor(Ui.outline(this@TafsirActivity))
        layoutParams = LinearLayout.LayoutParams(Ui.dp(this@TafsirActivity, 1f), Ui.dp(this@TafsirActivity, height.toFloat()))
    }

    private fun chip(text: String, selected: Boolean, onClick: () -> Unit) = TextView(this).apply {
        val ctx = this@TafsirActivity
        this.text = text
        textSize = 12.5f
        typeface = Fonts.bold(ctx)
        gravity = Gravity.CENTER
        setPadding(Ui.dp(ctx, 8f), Ui.dp(ctx, 6f), Ui.dp(ctx, 8f), Ui.dp(ctx, 6f))
        setTextColor(if (selected) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx))
        background = Ui.rounded(Ui.chipSurface(ctx), 16f, ctx).apply {
            if (selected) setStroke(Ui.dp(ctx, 1.2f), Ui.primary(ctx))
        }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        isClickable = true
        setOnClickListener { onClick() }
    }

    /** One of the two buttons: an icon and its words, in the page's own style. */
    private fun actionButton(text: String, iconRes: Int, onClick: () -> Unit) = TextView(this).apply {
        val ctx = this@TafsirActivity
        setText(text)
        textSize = 12.5f
        typeface = Fonts.bold(ctx)
        setTextColor(Ui.primary(ctx))
        gravity = Gravity.CENTER
        val mark = androidx.core.content.ContextCompat.getDrawable(ctx, iconRes)
        mark?.setBounds(0, 0, Ui.dp(ctx, 15f), Ui.dp(ctx, 15f))
        mark?.setTint(Ui.primary(ctx))
        setCompoundDrawables(mark, null, null, null)
        compoundDrawablePadding = Ui.dp(ctx, 6f)
        setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 10f), Ui.dp(ctx, 6f), Ui.dp(ctx, 10f))
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        isClickable = true
        setOnClickListener { onClick() }
    }

    /** The ayah and its tafsir, as one message he can send. */
    private fun shareVerse() {
        val body = Quran.verse(this, surah, ayah) + "\n\n" +
            Quran.surahName(this, surah) + " - " + TimeFmt.digits(ayah.toString()) + "\n\n" +
            text(this, source, surah, ayah) + "\n\n" + getString(source.titleRes)
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TEXT, body)
        }
        runCatching { startActivity(android.content.Intent.createChooser(send, getString(R.string.tafsir_share))) }
    }

    private fun copyVerse() {
        val clipboard = getSystemService(android.content.ClipboardManager::class.java)
        val body = Quran.verse(this, surah, ayah) + "\n\n" +
            Quran.surahName(this, surah) + " - " + TimeFmt.digits(ayah.toString())
        runCatching { clipboard?.setPrimaryClip(android.content.ClipData.newPlainText(getString(R.string.app_name), body)) }
        android.widget.Toast.makeText(this, getString(R.string.tafsir_copied), android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun render() {
        headerHost.removeAllViews()
        holder.removeAllViews()
        footerHost.removeAllViews()
        val ctx = this
        val last = Quran.verses(ctx).count { it.surah == surah }

        // The pinned header: the label, the sura and the ayah's place, then the two sources.
        val head = card(6)
        val hc = column(10f, 8f)
        hc.addView(label(
            getString(
                R.string.tafsir_header_fmt,
                getString(R.string.tafsir_title),
                Quran.surahName(ctx, surah),
                TimeFmt.digits(ayah.toString()),
                TimeFmt.digits(last.toString())
            ),
            14f, Ui.primary(ctx)
        ).apply { maxLines = 1 })
        val chips = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(ctx, 8f), 0, 0)
        }
        for ((index, s) in Source.entries.withIndex()) {
            if (index > 0) {
                chips.addView(verticalLine(16).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        Ui.dp(ctx, 1f), Ui.dp(ctx, 16f)
                    ).apply { marginStart = Ui.dp(ctx, 4f); marginEnd = Ui.dp(ctx, 4f) }
                })
            }
            chips.addView(chip(getString(R.string.tafsir_body_fmt, getString(s.titleRes)), s == source) {
                source = s
                render()
            })
        }
        hc.addView(chips)
        head.addView(hc)
        headerHost.addView(head)

        // The ayah itself.
        val verse = card(8)
        val vc = column(12f, 10f)
        // The verse is set in the same face as the mushaf page, so it reads the same in both places.
        // The ayah is sacred text. The Hafs face gets the two substitutions it needs; any other
        // face takes the verse exactly as stored.
        val rawVerse = Quran.verse(ctx, surah, ayah)
        val verseText = if (Fonts.isUthmaniFace(ctx, prefs.mushafFace))
            com.abobakerahmed.rafiq.core.ArabicText.forHafs(rawVerse) else rawVerse
        vc.addView(label(verseText, 19f, Ui.onSurface(ctx)).apply {
            gravity = Gravity.CENTER
            typeface = Fonts.mushafFace(ctx, prefs.mushafFace, prefs.appFont)
            tag = Fonts.KEEP_TAG
            // Compact: the ayah is a card of its own, and its lines sit close enough to read as one
            // passage instead of a column of separate lines.
            setLineSpacing(0f, 1.15f)
        })
        verse.addView(vc)
        holder.addView(verse)

        // Copy and share, side by side with a line between them.
        val actions = card(8)
        val ac = column(6f, 2f)
        val buttons = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        buttons.addView(actionButton(getString(R.string.tafsir_copy), R.drawable.ic_copy) { copyVerse() })
        buttons.addView(verticalLine(20))
        buttons.addView(actionButton(getString(R.string.tafsir_share), R.drawable.ic_share) { shareVerse() })
        ac.addView(buttons)
        actions.addView(ac)
        holder.addView(actions)

        // The tafsir, in the face and size he chose, small enough to read a whole passage at once.
        val body = card(4)
        val bc = column(12f, 10f)
        bc.addView(label(getString(R.string.tafsir_body_fmt, getString(source.titleRes)), 12.5f, Ui.primary(ctx)))
        val tafsirFace = Fonts.mushafFace(ctx, prefs.tafsirFace, prefs.appFont)
        val tafsirSize = 13f * (prefs.tafsirTextScale.coerceIn(50, 200) / 100f)
        // The stored text carries marks no letter stands under, and the faces other than the
        // Uthmani one cannot draw the Quranic marks at all. Both are settled before it is drawn,
        // so a mark can never come out as a broken dot in the middle of a word.
        val tafsirText = com.abobakerahmed.rafiq.core.ArabicText.forFace(
            text(ctx, source, surah, ayah), Fonts.isUthmaniFace(ctx, prefs.tafsirFace)
        )
        bc.addView(label(tafsirText, tafsirSize, Ui.onSurface(ctx)).apply {
            typeface = tafsirFace
            setLineSpacing(0f, 1.45f)
            setPadding(0, Ui.dp(ctx, 6f), 0, Ui.dp(ctx, 6f))
        })
        bc.addView(label(getString(source.authorRes), 11f, Ui.onSurfaceVariant(ctx)))
        body.addView(bc)
        holder.addView(body)

        // The two neighbouring ayahs, pinned at the foot of the screen: they belong to the page, not
        // to the passage, so their place never moves with the length of the tafsir.
        val nav = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val labels = listOf(getString(R.string.tafsir_prev), getString(R.string.tafsir_next))
        val enabled = listOf(ayah > 1, ayah < last)
        for ((index, text) in labels.withIndex()) {
            val step = if (index == 0) -1 else 1
            val on = enabled[index]
            val navCard = card(0).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (index == 0) marginEnd = Ui.dp(ctx, 5f) else marginStart = Ui.dp(ctx, 5f)
                }
                isClickable = on
                isEnabled = on
                alpha = if (on) 1f else 0.45f
                setOnClickListener { if (on) { ayah += step; render() } }
            }
            navCard.addView(column(10f, 11f).apply {
                addView(label(text, 13.5f, Ui.primary(ctx)).apply { gravity = Gravity.CENTER })
            })
            nav.addView(navCard)
        }
        footerHost.addView(nav)
    }
}
