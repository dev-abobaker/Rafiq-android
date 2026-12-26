package com.abobakerahmed.rafiq.core

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import com.abobakerahmed.rafiq.R
import java.io.File
import java.util.UUID

/**
 * Bundled adhan recordings plus sounds the user brings from his phone.
 *
 * A picked file is copied into app storage and verified to play before it is offered,
 * because a prayer alarm that silently plays nothing is the worst failure here.
 */
object SoundStore {

    // The two adhan recordings he keeps, and the full adhan as a third choice.
    const val BUNDLED_QATAMI = "bundled:qatami"
    const val BUNDLED_FAJR_ALAFASY = "bundled:fajr_alafasy"
    // The alert sounds, in the order he listed them.
    const val BUNDLED_RAFIQ = "bundled:rafiq_tone"
    const val BUNDLED_QIYAM_ALERT = "bundled:qiyam"
    const val BUNDLED_SUHOOR = "bundled:suhoor"
    // His own recordings, each one belonging to a single situation.
    const val BUNDLED_ADHAN_KAMIL = "bundled:adhan_kamil"
    const val BUNDLED_IQAMA_HUSARY = "bundled:iqama_husary"
    const val BUNDLED_IQAMA_PHRASE = "bundled:iqama_phrase"
    const val BUNDLED_ADHKAR_ALERT = "bundled:adhkar_alert"
    const val BUNDLED_PRE_SALLATI = "bundled:pre_sallati"
    const val BUNDLED_DUA_AFTER_ADHAN = "bundled:dua_after_adhan"
    const val BUNDLED_SALAWAT = "bundled:salawat"
    const val BUNDLED_QIYAM = "bundled:qiyam"

    /** A ringtone the phone itself owns, kept by its uri so it is not copied. */
    const val SYSTEM_PREFIX = "system:"

    fun systemId(uri: Uri): String = SYSTEM_PREFIX + uri.toString()

    /** Which situation a sound belongs to, so a picker offers only its own sounds. */
    enum class Slot { ADHAN, IQAMA, PRE, ADHKAR, GENERAL, DUA, SALAWAT, QIYAM }

    data class Option(val id: String, val label: String)

    private const val PREFS = "custom_sounds"
    private const val DIR = "sounds"

    private fun rawId(id: String): Int? = when (id) {
        BUNDLED_QATAMI -> R.raw.adhan_qatami
        BUNDLED_SUHOOR -> R.raw.suhoor
        BUNDLED_RAFIQ -> R.raw.rafiq_tone
        BUNDLED_FAJR_ALAFASY -> R.raw.adhan_fajr_alafasy
        BUNDLED_ADHAN_KAMIL -> R.raw.adhan_other
        BUNDLED_IQAMA_HUSARY -> R.raw.iqama_husary
        BUNDLED_IQAMA_PHRASE -> R.raw.iqama_phrase
        BUNDLED_ADHKAR_ALERT -> R.raw.adhkar_alert
        BUNDLED_PRE_SALLATI -> R.raw.pre_sallati
        BUNDLED_DUA_AFTER_ADHAN -> R.raw.dua_after_adhan
        BUNDLED_SALAWAT -> R.raw.salawat
        BUNDLED_QIYAM -> R.raw.qiyam
        else -> null
    }

    private fun bundledLabel(context: Context, id: String): String? = when (id) {
        BUNDLED_QATAMI -> context.getString(R.string.reciter_qatami)
        BUNDLED_SUHOOR -> context.getString(R.string.sound_suhoor)
        BUNDLED_RAFIQ -> context.getString(R.string.sound_rafiq)
        BUNDLED_FAJR_ALAFASY -> context.getString(R.string.reciter_fajr_alafasy)
        BUNDLED_ADHAN_KAMIL -> context.getString(R.string.sound_adhan_kamil)
        BUNDLED_IQAMA_HUSARY -> context.getString(R.string.sound_iqama_husary)
        BUNDLED_IQAMA_PHRASE -> context.getString(R.string.sound_iqama_phrase)
        BUNDLED_ADHKAR_ALERT -> context.getString(R.string.sound_adhkar_alert)
        BUNDLED_PRE_SALLATI -> context.getString(R.string.sound_pre_sallati)
        BUNDLED_DUA_AFTER_ADHAN -> context.getString(R.string.sound_dua_after)
        BUNDLED_SALAWAT -> context.getString(R.string.sound_salawat)
        BUNDLED_QIYAM -> context.getString(R.string.sound_qiyam)
        else -> null
    }

    /** The bundled sounds, in the order his list names them. */
    fun bundledOptions(context: Context): List<Option> = listOf(
        BUNDLED_RAFIQ, BUNDLED_QIYAM, BUNDLED_PRE_SALLATI, BUNDLED_DUA_AFTER_ADHAN,
        BUNDLED_SALAWAT, BUNDLED_ADHKAR_ALERT, BUNDLED_SUHOOR,
        BUNDLED_FAJR_ALAFASY, BUNDLED_QATAMI, BUNDLED_ADHAN_KAMIL,
        BUNDLED_IQAMA_HUSARY, BUNDLED_IQAMA_PHRASE
    ).mapNotNull { id -> bundledLabel(context, id)?.let { Option(id, it) } }

    fun customOptions(context: Context): List<Option> {
        val out = ArrayList<Option>()
        for (entry in prefs(context).all) {
            val name = entry.value as? String ?: continue
            out.add(Option(entry.key, context.getString(R.string.sound_custom_label, name)))
        }
        out.sortBy { it.label }
        return out
    }

    fun options(context: Context): List<Option> = bundledOptions(context) + customOptions(context)

    /** The situation a bundled sound belongs to. Anything not listed is a general alert. */
    fun slotOf(id: String): Slot = when (id) {
        BUNDLED_FAJR_ALAFASY, BUNDLED_QATAMI, BUNDLED_ADHAN_KAMIL -> Slot.ADHAN
        BUNDLED_IQAMA_HUSARY, BUNDLED_IQAMA_PHRASE -> Slot.IQAMA
        BUNDLED_PRE_SALLATI -> Slot.PRE
        BUNDLED_DUA_AFTER_ADHAN -> Slot.DUA
        BUNDLED_SALAWAT -> Slot.SALAWAT
        BUNDLED_QIYAM -> Slot.QIYAM
        BUNDLED_ADHKAR_ALERT -> Slot.ADHKAR
        else -> Slot.GENERAL
    }

    /** Only the sounds that belong to [slot], plus the ones he brought from the phone. */
    fun options(context: Context, slot: Slot): List<Option> =
        bundledOptions(context).filter { slotOf(it.id) == slot } + customOptions(context)

    fun label(context: Context, id: String): String =
        if (id.startsWith(SYSTEM_PREFIX)) {
            val uri = runCatching { Uri.parse(id.removePrefix(SYSTEM_PREFIX)) }.getOrNull()
            val title = uri?.let {
                runCatching { android.media.RingtoneManager.getRingtone(context, it)?.getTitle(context) }.getOrNull()
            }
            title?.takeIf { it.isNotBlank() } ?: context.getString(R.string.sound_system_alarm)
        } else bundledLabel(context, id)
            ?: prefs(context).getString(id, null)?.let { context.getString(R.string.sound_custom_label, it) }
            ?: context.getString(R.string.sound_rafiq)

    fun uri(context: Context, id: String): Uri? {
        if (id.startsWith(SYSTEM_PREFIX)) {
            return runCatching { Uri.parse(id.removePrefix(SYSTEM_PREFIX)) }.getOrNull()
        }
        rawId(id)?.let { return Uri.parse("android.resource://" + context.packageName + "/" + it) }
        val file: File = fileFor(context, id)
        return if (file.exists()) Uri.fromFile(file) else null
    }

    private fun fileFor(context: Context, id: String): File {
        val dir: File = File(context.filesDir, DIR)
        return File(dir, id.substringAfter("custom:"))
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Copies [source] into app storage and proves the copy decodes. Returns the new sound id,
     * or null when the file cannot be read as audio.
     */
    fun import(context: Context, source: Uri, displayName: String): String? {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val ext = source.lastPathSegment?.substringAfterLast('.', "audio")?.take(5) ?: "audio"
        val id = "custom:" + UUID.randomUUID().toString().take(8) + "." + ext
        val target = File(dir, id.substringAfter("custom:"))
        return try {
            context.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (!plays(target)) {
                target.delete()
                return null
            }
            prefs(context).edit().putString(id, displayName).apply()
            id
        } catch (t: Throwable) {
            target.delete()
            null
        }
    }

    /** True when the file decodes and has real duration. */
    fun plays(file: File): Boolean {
        val player = MediaPlayer()
        return try {
            player.setDataSource(file.absolutePath)
            player.prepare()
            player.duration > 400
        } catch (t: Throwable) {
            false
        } finally {
            runCatching { player.release() }
        }
    }

    fun delete(context: Context, id: String): Boolean {
        if (!id.startsWith("custom:")) return false
        fileFor(context, id).delete()
        prefs(context).edit().remove(id).apply()
        return true
    }

    fun exists(context: Context, id: String): Boolean =
        rawId(id) != null || id.startsWith(SYSTEM_PREFIX) ||
            (id.startsWith("custom:") && fileFor(context, id).exists())

    /** Falls back to the plain chime when a sound has gone missing. */
    fun safeId(context: Context, id: String): String = if (exists(context, id)) id else BUNDLED_RAFIQ
}
