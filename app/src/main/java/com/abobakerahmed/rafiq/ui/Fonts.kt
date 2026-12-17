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
    const val FONT_LAST = 3

    // The mushaf used to have its own three choices; it now shares the same four.
    const val MUSHAF_UTHMANI = FONT_UTHMANI
    const val MUSHAF_APP = FONT_READEX
    const val MUSHAF_DEVICE = FONT_DEVICE

    /** Resolved once per choice and weight, so the same instance comes back every pass. */
    private val cache = HashMap<Int, Typeface?>()

    fun appFace(context: Context, choice: Int): Typeface? = when (choice) {
        FONT_READEX -> ResourcesCompat.getFont(context, R.font.readex_pro)
        FONT_UTHMANI -> ResourcesCompat.getFont(context, R.font.uthmanic_hafs)
        FONT_FILE -> fileFace(context)
        else -> null
    }

    /** The bold companion of whichever app face is chosen, used for headings. */
    fun bold(context: Context): Typeface = Typeface.create(
        appFace(context, com.abobakerahmed.rafiq.core.Prefs(context).appFont) ?: Typeface.DEFAULT,
        Typeface.BOLD
    )

    /** The face the user brought in, loaded once and remembered with the path it came from. */
    private var fileCache: Pair<String, Typeface?>? = null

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
    fun importFont(context: Context, uri: android.net.Uri): String? {
        val dir = java.io.File(context.filesDir, "fonts").apply { mkdirs() }
        val target = java.io.File(dir, "app-font")
        return try {
            val head = ByteArray(4)
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
                target.inputStream().use { it.read(head) }
            } ?: return null
            val tag = String(head, Charsets.ISO_8859_1)
            val looksLikeFont = (head[0].toInt() == 0x00 && head[1].toInt() == 0x01 && head[2].toInt() == 0x00 &&
                head[3].toInt() == 0x00) || tag == "OTTO" || tag == "true" || tag == "ttcf" || tag == "typ1"
            if (!looksLikeFont) {
                target.delete()
                return null
            }
            // A file can carry the right header and still fail to load, so load it once here.
            val face = runCatching { Typeface.createFromFile(target) }.getOrNull()
            if (face == null || face === Typeface.DEFAULT) {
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
        val face = appFace(context, choice)
        val resolved = when {
            face != null -> Typeface.create(face, if (bold) Typeface.BOLD else Typeface.NORMAL)
            bold -> Typeface.DEFAULT_BOLD
            else -> Typeface.DEFAULT
        }
        cache[key] = resolved
        return resolved
    }

    /** Walks the screen and sets the chosen face, leaving the mushaf page on its own face. */
    fun apply(root: View, appFont: Int) {
        when (root) {
            is TextView -> {
                if (root.tag == KEEP_TAG) return
                val bold = root.typeface?.isBold ?: false
                val face = target(root.context, appFont, bold)
                if (root.typeface !== face) root.typeface = face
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
        decor.viewTreeObserver.addOnGlobalLayoutListener { apply(decor, appFont) }
    }

    /** The face the mushaf text is set in: Uthmani, the app font, or the device font. */
    fun mushafFace(context: Context, face: Int, appFont: Int): Typeface =
        appFace(context, face) ?: Typeface.DEFAULT

    private fun legacyMushafFace(context: Context, face: Int, appFont: Int): Typeface = when (face) {
        MUSHAF_UTHMANI -> ResourcesCompat.getFont(context, R.font.uthmanic_hafs)
            ?: ResourcesCompat.getFont(context, R.font.amiri_quran) ?: Typeface.DEFAULT
        MUSHAF_APP -> appFace(context, appFont) ?: Typeface.DEFAULT
        else -> Typeface.DEFAULT
    }
}
