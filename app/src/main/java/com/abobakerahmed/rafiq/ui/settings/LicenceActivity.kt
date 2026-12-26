package com.abobakerahmed.rafiq.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.abobakerahmed.rafiq.BuildConfig
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.ui.BaseActivity
import com.abobakerahmed.rafiq.ui.Fonts
import com.abobakerahmed.rafiq.ui.Headers
import com.abobakerahmed.rafiq.ui.Ui

/**
 * «التراخيص والبيانات القانونية»: a document, not a page of cards. The header band, then four tabs —
 * التطبيق، المطور، النشر والتعديل، التراخيص — which jump to their sections inside this same page,
 * and under them one continuous document: solid marks beside the section titles, the titles and the
 * sub-titles in the accent, the data under them in the faint reading colour, a rule between the
 * sections, and the two dangerous warnings in real red.
 */
class LicenceActivity : BaseActivity() {

    companion object {
        fun intent(context: Context): Intent = Intent(context, LicenceActivity::class.java)

        /** The developer's own page. */
        const val PROFILE = "https://github.com/Dev-Abobaker"

        /** The Rafiq repository itself, the address he gave. */
        const val REPO = "https://github.com/dev-abobaker/Rafiq-android"
        private const val RED = 0xFFE53935.toInt()
    }

    private var tab = 0
    private lateinit var document: LinearLayout
    private lateinit var tabs: LinearLayout
    private lateinit var scroll: ScrollView
    /** The child index each of the four sections starts at, so a tab can jump to it. */
    private val sectionStarts = ArrayList<Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ctx = this
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.color(ctx, android.R.attr.colorBackground))
            val side = Ui.dp(ctx, 8f)
            setPadding(side, Ui.dp(ctx, 8f), side, Ui.dp(ctx, 6f))
        }
        root.addView(
            Headers.build(
                ctx, R.string.licence_page_title, R.drawable.ic_shield,
                trailing = listOf(Headers.control(ctx, R.drawable.ic_chevron) { finish() })
            )
        )
        tabs = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(ctx, 6f) }
        }
        root.addView(tabs)
        scroll = ScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        document = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 10f), Ui.dp(ctx, 2f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f))
        }
        scroll.addView(document)
        root.addView(scroll)
        setContentView(root)
        build()
    }

    private fun build() {
        val ctx = this
        tabs.removeAllViews()
        val labels = listOf(
            R.string.licence_tab_app,
            R.string.licence_tab_developer,
            R.string.licence_tab_publish,
            R.string.licence_tab_licences
        )
        for ((index, label) in labels.withIndex()) {
            val on = index == tab
            val cell = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                isClickable = true
                isFocusable = true
                setOnClickListener { jumpTo(index) }
            }
            cell.addView(TextView(ctx).apply {
                setText(label)
                textSize = 12.5f
                typeface = Fonts.bold(ctx)
                gravity = Gravity.CENTER
                setTextColor(if (on) Ui.primary(ctx) else Ui.onSurfaceVariant(ctx))
                setPadding(Ui.dp(ctx, 2f), Ui.dp(ctx, 9f), Ui.dp(ctx, 2f), Ui.dp(ctx, 6f))
            })
            // The selected tab is marked by the accent rule under it: the page is a document, and
            // the only colour on it is the titles, the marks beside them and this rule.
            cell.addView(android.view.View(ctx).apply {
                setBackgroundColor(if (on) Ui.primary(ctx) else 0x00000000)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 2f)
                )
            })
            tabs.addView(cell)
        }

        // One page: the four sections are all here, in order, and the tabs are anchors into it.
        document.removeAllViews()
        sectionStarts.clear()
        sectionStarts.add(0)
        appTab()
        divider()
        sectionStarts.add(document.childCount)
        developerTab()
        divider()
        sectionStarts.add(document.childCount)
        publishTab()
        divider()
        sectionStarts.add(document.childCount)
        licencesTab()
    }

    /** Jumps to one of the four sections of the same page. */
    private fun jumpTo(index: Int) {
        tab = index
        build()
        scroll.post {
            val child = document.getChildAt(sectionStarts.getOrElse(index) { 0 })
            scroll.smoothScrollTo(0, child?.top ?: 0)
        }
    }

    // ---------- the four sections ----------

    private fun appTab() {
        heading(R.string.licence_sec_app, R.drawable.ic_info_solid)
        field(getString(R.string.licence_field_name), getString(R.string.app_name))
        field(getString(R.string.licence_field_function), getString(R.string.licence_field_function_value))
        field(
            getString(R.string.licence_field_version),
            getString(R.string.licence_version_fmt, com.abobakerahmed.rafiq.core.Updates.installedLabel(this)) +
                " · " + getString(R.string.licence_premium)
        )
        field(getString(R.string.licence_field_package), BuildConfig.APPLICATION_ID)
        subHeading(getString(R.string.licence_field_scope))
        body(getString(R.string.licence_field_scope_body))
    }

    private fun developerTab() {
        heading(R.string.licence_sec_developer, R.drawable.ic_code)
        // The developer card's own words, centred and in the accent, exactly as the card shows them.
        credit(getString(R.string.footer_dev))
        body(getString(R.string.footer_dua), centre = true)
        body(getString(R.string.footer_sadaqah), centre = true)
        body(getString(R.string.licence_rights_line), centre = true)
        subHeading(getString(R.string.contact_title))
        for ((label, url, icon) in channels()) {
            linkRow(label, url, icon)
        }
    }

    private fun licencesTab() {
        heading(R.string.licence_sec_licences, R.drawable.ic_shield)
        subHeading(getString(R.string.licence_rights))
        body(getString(R.string.licence_rights_body))
        // One item for the bundled files: the description, then the list itself.
        subHeading(getString(R.string.licence_third_party))
        body(getString(R.string.licence_third_party_body))
        for ((name, terms) in fileLicences()) {
            // The file names are English, so they always start on the left.
            TextView(this).apply {
                text = name
                textSize = 11.5f
                typeface = Fonts.bold(this@LicenceActivity)
                setTextColor(Ui.primary(this@LicenceActivity))
                setPadding(0, Ui.dp(this@LicenceActivity, 7f), 0, 0)
                textDirection = TextView.TEXT_DIRECTION_LTR
                textAlignment = android.view.View.TEXT_ALIGNMENT_GRAVITY
                gravity = Gravity.LEFT
            }.also { document.addView(it) }
            TextView(this).apply {
                text = terms
                textSize = 10.5f
                setTextColor(Ui.onSurfaceVariant(this@LicenceActivity))
                setPadding(0, Ui.dp(this@LicenceActivity, 1f), 0, 0)
            }.also { document.addView(it) }
        }
    }

    private fun publishTab() {
        heading(R.string.licence_sec_publish, R.drawable.ic_bookmark)
        subHeading(getString(R.string.licence_no_modify), warning = true)
        body(getString(R.string.licence_no_modify_body), warning = true)
        subHeading(getString(R.string.licence_source))
        body(getString(R.string.licence_source_body))
        subHeading(getString(R.string.licence_sec_repo))
        body(getString(R.string.licence_repo_body))
        linkRow("GitHub", REPO, R.drawable.ic_github)
        subHeading(getString(R.string.licence_disclaimer), warning = true)
        body(getString(R.string.licence_disclaimer_body), warning = true)
    }

    // ---------- the document's own type ----------

    /** A section's title: a solid mark in the accent, then the title itself in the accent. */
    private fun heading(titleRes: Int, iconRes: Int) {
        val ctx = this
        document.addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 4f))
            addView(ImageView(ctx).apply {
                setImageResource(iconRes)
                imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(ctx))
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 17f), Ui.dp(ctx, 17f))
            })
            addView(TextView(ctx).apply {
                setText(titleRes)
                textSize = 17f
                typeface = Fonts.bold(ctx)
                setTextColor(Ui.primary(ctx))
                setPadding(Ui.dp(ctx, 8f), 0, 0, 0)
            })
        })
    }

    /** A sub-title in the accent, with the data under it in the faint colour. */
    private fun subHeading(text: String, warning: Boolean = false) {
        document.addView(TextView(this).apply {
            this.text = text
            textSize = 13f
            typeface = Fonts.bold(this@LicenceActivity)
            setTextColor(if (warning) RED else Ui.primary(this@LicenceActivity))
            setPadding(0, Ui.dp(this@LicenceActivity, 10f), 0, Ui.dp(this@LicenceActivity, 2f))
        })
    }

    private fun body(text: String, warning: Boolean = false, centre: Boolean = false) {
        document.addView(TextView(this).apply {
            this.text = text
            textSize = 11.5f
            if (centre) gravity = Gravity.CENTER
            setTextColor(if (warning) RED else Ui.onSurfaceVariant(this@LicenceActivity))
            setLineSpacing(Ui.dp(this@LicenceActivity, 3f).toFloat(), 1f)
            setPadding(0, 0, 0, Ui.dp(this@LicenceActivity, 2f))
        })
    }

    /** One line of the document's data, written inline: «الاسم : رفيق». */
    private fun field(label: String, value: String, small: Boolean = false) {
        document.addView(TextView(this).apply {
            text = label + " : " + value
            // A long value drops a size so it stays on one line: the phrase is one unit, and a
            // year alone on a second line reads as a mistake.
            textSize = if (small) 11.5f else 13f
            setTextColor(Ui.onSurfaceVariant(this@LicenceActivity))
            setPadding(0, Ui.dp(this@LicenceActivity, 7f), 0, 0)
            textDirection = TextView.TEXT_DIRECTION_FIRST_STRONG
            textAlignment = TextView.TEXT_ALIGNMENT_VIEW_START
        })
    }

    /** The developer's own line: centred and in the accent, the way the card outside shows it. */
    private fun credit(text: String) {
        document.addView(TextView(this).apply {
            this.text = text
            textSize = 13f
            typeface = Fonts.bold(this@LicenceActivity)
            setTextColor(Ui.primary(this@LicenceActivity))
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@LicenceActivity, 10f), 0, Ui.dp(this@LicenceActivity, 2f))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })
    }

    /** A rule between one section and the next. */
    private fun divider() {
        document.addView(android.view.View(this).apply {
            setBackgroundColor(Ui.outline(this@LicenceActivity))
            alpha = 0.6f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1
            ).apply { topMargin = Ui.dp(this@LicenceActivity, 12f) }
        })
    }

    /**
     * A channel on one line, laid out the way the contact card outside lays it out — the address,
     * the name, then the mark — with no card around it. The data is English, so the line always
     * reads left to right and starts on the left.
     */
    private fun linkRow(label: String, url: String, iconRes: Int) {
        val ctx = this
        document.addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(ctx, 44f)
            layoutDirection = LinearLayout.LAYOUT_DIRECTION_LTR
            isClickable = true
            isFocusable = true
            setOnClickListener {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }
            addView(TextView(ctx).apply {
                // The address as he reads it: no scheme, and the number with its plus.
                text = url.removePrefix("mailto:").removePrefix("https://")
                    .let { if (it.startsWith("wa.me/")) "wa.me/+" + it.removePrefix("wa.me/").removePrefix("+") else it }
                textSize = 12f
                setTextColor(Ui.onSurfaceVariant(ctx))
                // The whole address, wrapped rather than cut: a link shortened in the middle
                // cannot be read or typed.
                maxLines = 2
                ellipsize = null
                textAlignment = android.view.View.TEXT_ALIGNMENT_GRAVITY
                gravity = Gravity.LEFT
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(ctx).apply {
                text = label
                textSize = 12.5f
                // The channel's name is the title of its line: it takes the accent.
                setTextColor(Ui.primary(ctx))
                setPadding(Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 10f), 0)
            })
            addView(ImageView(ctx).apply {
                setImageResource(iconRes)
                imageTintList = android.content.res.ColorStateList.valueOf(Ui.primary(ctx))
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 17f), Ui.dp(ctx, 17f))
            })
        })
    }

    /** The channels to reach him. The repository has its own row in the publishing section. */
    private fun channels(): List<Triple<String, String, Int>> = listOf(
        Triple("WhatsApp", "https://wa.me/201029881145", R.drawable.ic_whatsapp),
        Triple("Telegram", "https://t.me/AbobakerHemida", R.drawable.ic_telegram),
        Triple("Gmail", "mailto:abobaker.hemida@gmail.com", R.drawable.ic_gmail),
        Triple("GitHub", PROFILE, R.drawable.ic_github)
    )

    /**
     * Every file that travels inside the package and whose licence is not the app's own, with the
     * terms it carries. A file with no external licence names its owner and asks God's reward.
     */
    private fun fileLicences(): List<Pair<String, String>> {
        val rights = getString(R.string.lic_rights)
        fun owner(name: String) = name + " · " + rights
        // Fonts first, then the data, then the sounds: the audio licences come last.
        return listOf(
            "readex_pro.ttf" to "Readex Pro, Google Fonts · " + getString(R.string.lic_ofl),
            "uthmanic_hafs.ttf" to "King Fahd Complex (KFGQPC) · " + getString(R.string.lic_kfgqpc),
            "kfgqpc_uthman_taha_naskh_bold.ttf" to
                "KFGQPC Uthman Taha Naskh Bold · " + getString(R.string.lic_kfgqpc_taha),
            "quran_text.tsv, quran_suras.tsv, quran_juz.tsv, quran_pages.tsv, quran_slugs.tsv" to
                getString(R.string.lic_quran),
            "mushaf/" to getString(R.string.lic_layout),
            "cities.tsv" to getString(R.string.lic_geonames),
            "tafsir/" to getString(R.string.lic_tafsir),
            "adhan_fajr_alafasy.mp3" to owner("العفاسي"),
            "qatami.mp3" to owner("القطامي"),
            "iqama_husary.mp3" to owner("الحصري"),
            "suhoor.mp3" to owner("أبو أيوب"),
            "rafiq_tone.ogg" to getString(R.string.lic_rafiq_tone),
            "adhan_kamil.mp3" to rights,
            "adhkar_alert.mp3" to rights,
            "iqama_phrase.mp3" to rights,
            "pre_sallati.mp3" to rights,
            "dua_after_adhan.mp3" to rights,
            "qiyam.mp3" to rights,
            "salawat.mp3" to rights
        )
    }
}
