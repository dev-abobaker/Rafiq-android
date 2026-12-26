package com.abobakerahmed.rafiq.ui

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.abobakerahmed.rafiq.R

/**
 * The app face and the mushaf face, resolved in one place so every screen agrees.
 * A null typeface means the device font: the text keeps whatever the system provides.
 */
/** Sets one run of text in a given face, whatever face the rest of the line uses. */
class FaceSpan(private val face: Typeface) : android.text.style.MetricAffectingSpan() {
    override fun updateDrawState(tp: android.text.TextPaint) { tp.typeface = face }
    override fun updateMeasureState(tp: android.text.TextPaint) { tp.typeface = face }
}

object Fonts {

    const val KEEP_TAG = "keep-face"

    // The four faces every font setting offers, in the order he listed them: the bundled app
    // face, the Uthmani script, the phone's own font, or a font file the user brings in.
    const val FONT_READEX = 0
    const val FONT_UTHMANI = 1
    const val FONT_DEVICE = 2
    const val FONT_FILE = 3
    // The face he chose for the app itself. Appended, never inserted: the stored choice of every
    // existing setting is one of the four above and must keep its meaning.
    const val FONT_APP = 4
    // The KFGQPC Uthman Taha Naskh Bold he brought in, appended for the same reason. It is a bold
    // companion of the Hafs face above, so it sits beside it in the list and is read as Uthmani.
    const val FONT_TAHA = 5
    const val FONT_LAST = 5

    // The mushaf used to have its own three choices; it now shares the same four.
    const val MUSHAF_UTHMANI = FONT_UTHMANI
    const val MUSHAF_APP = FONT_READEX
    const val MUSHAF_DEVICE = FONT_DEVICE

    /**
     * The one font list in the app, in his order: «خط ريدكس برو، خط النسخ حفص، خط عثمان طه
     * العريض، خط التطبيق، خط الجهاز، تحميل خط محلي». Every chooser reads it from here: the app
     * font, the mushaf, the tafsir, the adhkar and the widget, so none of them can drift apart again.
     */
    fun values(): List<Int> = listOf(
        FONT_READEX, FONT_UTHMANI, FONT_TAHA, FONT_APP, FONT_DEVICE, FONT_FILE
    )

    /** The same list without one entry: the app's own chooser drops «خط التطبيق». */
    fun valuesExcept(excluded: Int): List<Int> = values().filter { it != excluded }

    fun choicesExcept(context: Context, excluded: Int): List<String> =
        valuesExcept(excluded).map { name(context, it) }

    /** The same list as names, in the language the screen is in. */
    fun choices(context: Context): List<String> = values().map { name(context, it) }

    /** The name of one choice, so a row and the list it opens always agree. */
    /**
     * The row's label. For the file entry it is the name of the font he loaded, so the row says which
     * font is in force; the picker's list keeps the plain entry name, because there the entry is the
     * action of loading a file, not the name of one.
     */
    fun loadedName(context: Context, choice: Int): String {
        if (choice == FONT_FILE) {
            val loaded = com.abobakerahmed.rafiq.core.Prefs(context).fontFileName
            if (loaded.isNotEmpty()) return loaded.substringBeforeLast('.')
        }
        return name(context, choice)
    }

    fun name(context: Context, choice: Int): String {
        return context.getString(
            when (choice) {
                FONT_UTHMANI -> R.string.font_uthmani
                FONT_TAHA -> R.string.font_uthmani_taha
                FONT_APP -> R.string.font_app
                FONT_DEVICE -> R.string.font_device
                FONT_FILE -> R.string.font_file
                else -> R.string.font_readex
            }
        )
    }

    /** Resolved once per choice and weight, so the same instance comes back every pass. */
    private val cache = HashMap<Int, Typeface?>()

    /** The face the app itself is set in, for «خط التطبيق» in a font list. */
    fun chosenAppFace(context: Context): Typeface? {
        val choice = runCatching { com.abobakerahmed.rafiq.core.Prefs(context).appFont }.getOrDefault(FONT_READEX)
        return if (choice == FONT_APP) ResourcesCompat.getFont(context, R.font.readex_pro) else appFace(context, choice)
    }

    fun appFace(context: Context, choice: Int): Typeface? = when (choice) {
        FONT_READEX -> ResourcesCompat.getFont(context, R.font.readex_pro)
        FONT_UTHMANI -> ResourcesCompat.getFont(context, R.font.uthmanic_hafs)
        FONT_TAHA -> ResourcesCompat.getFont(context, R.font.kfgqpc_uthman_taha_naskh_bold)
        FONT_FILE -> fileFace(context)
        // «خط التطبيق» is whatever face the app itself is set in, resolved here so every list that
        // offers it means the same thing. Before this it fell through to null and the caller fell
        // back to the Quran face, which is why choosing it did nothing.
        FONT_APP -> chosenAppFace(context)
        // «خط الجهاز» is the phone's own font, not a bundled Naskh face.
        FONT_DEVICE -> Typeface.DEFAULT
        else -> null
    }

    /** The bold companion of whichever app face is chosen, used for headings. */
    fun bold(context: Context): Typeface = runCatching {
        Typeface.create(
            appFace(context, com.abobakerahmed.rafiq.core.Prefs(context).appFont) ?: Typeface.DEFAULT,
            Typeface.BOLD
        )
    }.getOrElse { Typeface.DEFAULT_BOLD }

    /** The face the user brought in, loaded once and remembered with the path it came from. */
    private var fileCache: Pair<String, Typeface?>? = null

    /**
     * Called at every start: if a picked font was still on trial when the last run ended, that face is
     * what took the process down, so it is dropped and the app comes back on the safe face.
     * Returns true when a font was dropped.
     */
    fun dropFailedTrial(context: Context): Boolean {
        val prefs = com.abobakerahmed.rafiq.core.Prefs(context)
        if (prefs.fontTrialAt <= 0L) return false
        prefs.appFont = FONT_READEX
        prefs.fontTrialAt = 0L
        forgetFile(context)
        return true
    }

    /** Drops the picked font file and everything cached from it: the app goes back to a safe face. */
    fun forgetFile(context: Context) {
        com.abobakerahmed.rafiq.core.Prefs(context).fontFile = ""
        fileCache = null
        cache.clear()
    }

    private fun fileFace(context: Context): Typeface? {
        val path = com.abobakerahmed.rafiq.core.Prefs(context).fontFile
        if (path.isEmpty()) return null
        fileCache?.let { if (it.first == path) return it.second }
        val face = runCatching { Typeface.createFromFile(path) }.getOrNull()
        fileCache = path to face
        return face
    }

    /** Copies a font file the user picked into app storage and proves it loads. */
    /**
     * Copies the file the user picked into app storage and returns its path, or null when it is
     * not a font this phone can read. The picker hands over any file, so the check is the file's
     * own first bytes: every TrueType, OpenType and collection file starts with one of these,
     * whatever name or type the phone gave it.
     */
    /** Whether the file's own table directory carries this table, read without loading the face. */
    private fun hasTable(file: java.io.File, tag: String): Boolean = runCatching {
        java.io.RandomAccessFile(file, "r").use { input ->
            input.seek(4)
            val count = java.lang.Short.reverseBytes(input.readShort()).toInt()
            val tableTag = ByteArray(4)
            for (i in 0 until count) {
                input.seek(12L + i * 16L)
                input.readFully(tableTag)
                if (String(tableTag, Charsets.ISO_8859_1) == tag) return@use true
            }
            false
        }
    }.getOrDefault(false)

    /** The largest font file accepted: 12 MB. A font is a few hundred KB; anything huge is not one. */
    private const val MAX_FONT_BYTES = 12L * 1024 * 1024

    fun importFont(context: Context, uri: android.net.Uri): String? {
        val dir = java.io.File(context.filesDir, "fonts").apply { mkdirs() }
        val target = java.io.File(dir, "app-font")
        return try {
            // Copied out of the picker's URI first, into the app's own storage: a picker URI is not
            // a path, and a stream-backed or stale URI is one of the ways a face dies while loading.
            var copied = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        copied += read
                        if (copied > MAX_FONT_BYTES) {
                            output.flush()
                            target.delete()
                            return null
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return null
            if (copied < 12) {
                target.delete()
                return null
            }
            val head = ByteArray(4)
            target.inputStream().use { it.read(head) }
            val tag = String(head, Charsets.ISO_8859_1)
            // TrueType and OpenType only. A collection (ttcf), a web font (wOFF/wOF2) or a bitmap
            // font is refused here rather than handed to the font engine, which cannot fail safely.
            val trueType = head[0].toInt() == 0x00 && head[1].toInt() == 0x01 &&
                head[2].toInt() == 0x00 && head[3].toInt() == 0x00
            val openType = tag == "OTTO" || tag == "true" || tag == "typ1"
            if (!trueType && !openType) {
                target.delete()
                return null
            }
            // A file can carry the right header and still fail to load, so load it once here, off
            // the caller's thread is not needed for this single check: it is bounded and local.
            // A variable font (an fvar table) has taken the font engine down on real phones while it
            // shapes Arabic: the file loads, and the process dies later during layout, natively, where
            // nothing can catch it. It is refused here, before it is ever adopted.
            if (hasTable(target, "fvar")) {
                target.delete()
                return null
            }
            val face = runCatching { Typeface.createFromFile(target) }.getOrNull()
            if (face == null || face === Typeface.DEFAULT) {
                target.delete()
                return null
            }
            // And the face is made to shape a line of Arabic before it is kept: a font that cannot lay
            // out a word is not one this app can wear.
            val shapes = runCatching {
                val paint = android.graphics.Paint().apply { typeface = face; textSize = 24f }
                paint.measureText("بسم الله الرحمن الرحيم") > 0f
            }.getOrDefault(false)
            if (!shapes) {
                target.delete()
                return null
            }
            fileCache = null
            cache.clear()
            target.absolutePath
        } catch (t: Throwable) {
            target.delete()
            null
        }
    }

    private fun target(context: Context, choice: Int, bold: Boolean): Typeface? {
        val key = choice * 2 + if (bold) 1 else 0
        if (cache.containsKey(key)) return cache[key]
        // A face he brought in can be a variable font, a collection, or a file that loads and then
        // refuses a weight. None of that may reach the screen as a crash: the worst it can do is
        // fall back to the phone's own face.
        val resolved = runCatching {
            val face = if (choice == FONT_APP) chosenAppFace(context) else appFace(context, choice)
            when {
                face != null -> Typeface.create(face, if (bold) Typeface.BOLD else Typeface.NORMAL)
                bold -> Typeface.DEFAULT_BOLD
                else -> Typeface.DEFAULT
            }
        }.getOrElse { if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
        cache[key] = resolved
        return resolved
    }

    /** Walks the screen and sets the chosen face, leaving the mushaf page on its own face. */
    fun apply(root: View, appFont: Int) {
        when (root) {
            is TextView -> {
                if (root.tag == KEEP_TAG) return
                runCatching {
                    val bold = root.typeface?.isBold ?: false
                    val face = target(root.context, appFont, bold)
                    if (root.typeface !== face) root.typeface = face
                }
            }
            is ViewGroup -> for (i in 0 until root.childCount) apply(root.getChildAt(i), appFont)
        }
    }

    /**
     * Scales every text run in the tree by a ratio, in place, so a change of the app's text size
     * lands on the frame after the tap instead of waiting for a restart.
     */
    fun scale(root: View, ratio: Float) {
        if (ratio == 1f) return
        when (root) {
            is TextView -> {
                val px = root.textSize
                root.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px * ratio)
            }
            is ViewGroup -> for (i in 0 until root.childCount) scale(root.getChildAt(i), ratio)
        }
    }

    /**
     * Applies the face now and again after each layout pass, because screens build their rows
     * after they are shown. Setting the same instance twice is a no-op, so this settles.
     */
    fun install(activity: Activity, appFont: Int) {
        val decor = activity.window.decorView
        apply(decor, appFont)
        // The pass that runs after every layout reads the choice as it is now. It used to keep the
        // face it was installed with, which put the old font back a frame after every change.
        val prefs = com.abobakerahmed.rafiq.core.Prefs(activity)
        decor.viewTreeObserver.addOnGlobalLayoutListener { apply(decor, prefs.appFont) }
    }

    /**
     * True when the choice resolves to the Uthmani Hafs face itself. The marks are decided by the
     * face that is really drawn with, not by the id in the setting: «خط التطبيق» is the same face
     * when the app itself is set in Hafs, and the Quran's own marks must be kept for it too.
     */
    fun isUthmaniFace(context: Context, choice: Int): Boolean {
        // The Uthman Taha Bold is a Hafs face of the same family, so it carries the same marks.
        if (choice == FONT_TAHA) return true
        val face = appFace(context, choice) ?: return false
        val uthmani = ResourcesCompat.getFont(context, R.font.uthmanic_hafs) ?: return false
        if (face === uthmani || face.toString() == uthmani.toString()) return true
        val taha = runCatching {
            ResourcesCompat.getFont(context, R.font.kfgqpc_uthman_taha_naskh_bold)
        }.getOrNull() ?: return false
        return face === taha || face.toString() == taha.toString()
    }

    /** The face the mushaf text is set in: Uthmani, the app font, or the device font. */
    fun mushafFace(context: Context, face: Int, appFont: Int): Typeface =
        runCatching { appFace(context, face) }.getOrNull() ?: Typeface.DEFAULT

    private fun legacyMushafFace(context: Context, face: Int, appFont: Int): Typeface = when (face) {
        MUSHAF_UTHMANI -> ResourcesCompat.getFont(context, R.font.uthmanic_hafs) ?: Typeface.DEFAULT
        MUSHAF_APP -> appFace(context, appFont) ?: Typeface.DEFAULT
        else -> Typeface.DEFAULT
    }
}
