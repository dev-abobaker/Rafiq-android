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
import com.abobakerahmed.rafiq.core.Quran
import com.abobakerahmed.rafiq.core.TimeFmt
import com.abobakerahmed.rafiq.ui.BaseActivity
import com.abobakerahmed.rafiq.ui.Ui
import com.google.android.material.card.MaterialCardView
import org.json.JSONArray
import java.io.File

/** The offline tafsir of one ayah: Al-Muyassar inside the app, As-Saadi one tap away. */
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
            val arr = JSONArray(raw)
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
    private lateinit var holder: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        surah = intent.getIntExtra(EXTRA_SURAH, 1)
        ayah = intent.getIntExtra(EXTRA_AYAH, 1)
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Ui.color(this@TafsirActivity, android.R.attr.colorBackground))
            isFillViewport = true
        }
        holder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(this@TafsirActivity, 16f)
            setPadding(p, Ui.dp(this@TafsirActivity, 36f), p, p)
        }
        scroll.addView(holder)
        setContentView(scroll)
        render()
    }

    private fun card(): MaterialCardView {
        val ctx = this
        return MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 10f) }
            setCardBackgroundColor(Ui.color(ctx, com.google.android.material.R.attr.colorSurfaceContainer))
            radius = Ui.dp(ctx, 20f).toFloat()
            strokeWidth = Ui.dp(ctx, 1f)
            strokeColor = Ui.outline(ctx)
            cardElevation = 0f
        }
    }

    private fun column(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val h = Ui.dp(this@TafsirActivity, 14f)
        val v = Ui.dp(this@TafsirActivity, 12f)
        setPadding(h, v, h, v)
    }

    private fun label(text: String, size: Float, color: Int, font: Int = R.font.readex_pro) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        typeface = ResourcesCompat.getFont(this@TafsirActivity, font)
    }

    private fun chip(text: String, selected: Boolean, onClick: () -> Unit) = TextView(this).apply {
        val ctx = this@TafsirActivity
        this.text = text
        textSize = 13f
        typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
        gravity = Gravity.CENTER
        setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 7f), Ui.dp(ctx, 14f), Ui.dp(ctx, 7f))
        setTextColor(if (selected) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx))
        background = Ui.rounded(Ui.surfaceHigh(ctx), 18f, ctx).apply {
            if (selected) setStroke(Ui.dp(ctx, 1.2f), Ui.primary(ctx))
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = Ui.dp(ctx, 8f) }
        setOnClickListener { onClick() }
    }

    /** One of the two buttons under the ayah: an icon and its words, in the page's own style. */
    private fun actionButton(text: String, iconRes: Int, onClick: () -> Unit) = TextView(this).apply {
        val ctx = this@TafsirActivity
        setText(text)
        textSize = 12.5f
        typeface = com.abobakerahmed.rafiq.ui.Fonts.bold(ctx)
        setTextColor(Ui.primary(ctx))
        gravity = Gravity.CENTER
        val mark = androidx.core.content.ContextCompat.getDrawable(ctx, iconRes)
        mark?.setBounds(0, 0, Ui.dp(ctx, 15f), Ui.dp(ctx, 15f))
        mark?.setTint(Ui.primary(ctx))
        setCompoundDrawables(mark, null, null, null)
        compoundDrawablePadding = Ui.dp(ctx, 6f)
        setPadding(Ui.dp(ctx, 6f), Ui.dp(ctx, 8f), Ui.dp(ctx, 6f), Ui.dp(ctx, 8f))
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
        holder.removeAllViews()
        val ctx = this
        val last = Quran.verses(ctx).count { it.surah == surah }

        // Header card: title, reference and the two sources.
        val head = card()
        val hc = column()
        // «تفسير : المائدة » 1 / 120» on one line, the surah and the ayah's place in it beside the title.
        hc.addView(label(
            getString(R.string.tafsir_title) + " : " + Quran.surahName(ctx, surah) + " » " +
                TimeFmt.digits(ayah.toString()) + " / " + TimeFmt.digits(last.toString()),
            18f, Ui.primary(ctx), R.font.amiri_bold
        ).apply { maxLines = 2 })
        // The three sources share the row evenly, so none of them is pushed off the edge.
        val chips = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, Ui.dp(ctx, 10f), 0, 0)
        }
        for (s in Source.entries) chips.addView(chip(getString(s.titleRes), s == source) { source = s; render() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = Ui.dp(ctx, 6f)
            }
            textSize = 12.5f
            setPadding(Ui.dp(ctx, 4f), Ui.dp(ctx, 7f), Ui.dp(ctx, 4f), Ui.dp(ctx, 7f))
            maxLines = 1
        })
        hc.addView(chips)
        head.addView(hc)
        holder.addView(head)

        // The ayah.
        val verse = card()
        val vc = column()
        vc.addView(label(Quran.verse(ctx, surah, ayah), 22f, Ui.onSurface(ctx), R.font.amiri_quran).apply {
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.5f)
        })
        verse.addView(vc)
        holder.addView(verse)

        // Share and copy under the ayah, on a card of their own with air above and below it.
        val actions = card()
        val ac = column()
        val buttons = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(ctx, 6f), 0, Ui.dp(ctx, 6f))
        }
        buttons.addView(actionButton(
            getString(R.string.tafsir_share), R.drawable.ic_share
        ) { shareVerse() })
        buttons.addView(actionButton(
            getString(R.string.tafsir_copy), R.drawable.ic_copy
        ) { copyVerse() })
        ac.addView(buttons)
        actions.addView(ac)
        actions.layoutParams = (actions.layoutParams as LinearLayout.LayoutParams).apply {
            topMargin = Ui.dp(ctx, 10f)
            bottomMargin = Ui.dp(ctx, 10f)
        }
        holder.addView(actions)

        // The tafsir text.
        val body = card()
        val bc = column()
        bc.addView(label(getString(R.string.tafsir_body_fmt, getString(source.titleRes)), 13f, Ui.primary(ctx), R.font.readex_pro))
        bc.addView(label(text(ctx, source, surah, ayah), 16f, Ui.onSurface(ctx)).apply {
            setLineSpacing(0f, 1.45f)
            setPadding(0, Ui.dp(ctx, 8f), 0, Ui.dp(ctx, 8f))
        })
        bc.addView(label(getString(source.authorRes), 12f, Ui.onSurfaceVariant(ctx)))
        body.addView(bc)
        holder.addView(body)

        // Previous and next ayah.
        val nav = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val prev = card().apply { isClickable = true; setOnClickListener { if (ayah > 1) { ayah--; render() } } }
        val next = card().apply { isClickable = true; setOnClickListener { if (ayah < last) { ayah++; render() } } }
        val labels = listOf(getString(R.string.tafsir_prev), getString(R.string.tafsir_next))
        for ((index, c) in listOf(prev, next).withIndex()) {
            c.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                bottomMargin = Ui.dp(ctx, 10f)
                if (index == 0) marginStart = Ui.dp(ctx, 5f) else marginEnd = Ui.dp(ctx, 5f)
            }
            c.addView(column().apply {
                addView(label(labels[index], 14f, Ui.onSurface(ctx), R.font.readex_pro).apply { gravity = Gravity.CENTER })
            })
            nav.addView(c)
        }
        holder.addView(nav)
    }
}
