package com.abobakerahmed.rafiq.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.abobakerahmed.rafiq.R
import com.abobakerahmed.rafiq.ui.adhan.AdhanActivity

object Notifications {

    /**
     * The eight channels he named, one per kind of alert. Their ids never change, so the names in
     * Android's notification settings stay exactly these; when he picks a different sound for one
     * of them the channel is rebuilt under the same id, because Android fixes a channel's sound at
     * creation and a channel cannot be renamed into a new sound.
     */
    // Versioned on purpose. Android fixes a channel's sound and importance when the channel is
    // first created and ignores every later change, so a channel that was once made without a
    // sound stays silent for ever. New ids give every install a channel that is born with sound.
    const val CH_ADHAN = "ch_adhan_v4"

    /** Born silent on purpose: an alert that must not talk over the adhan posts here instead. */
    const val CH_QUIET = "ch_quiet_v1"

    /** The channel an alert should use right now: its own, or the quiet one during the adhan. */
    fun channelWhileAdhan(context: android.content.Context, normal: String): String =
        if (AdhanPlaying.on) CH_QUIET else normal
    const val CH_SALLATI = "ch_sallati_v4"
    const val CH_IQAMA = "ch_iqama_v4"
    const val CH_REMINDERS = "ch_reminders_v4"
    const val CH_SALAWAT = "ch_salawat_v4"
    const val CH_DUA = "ch_dua_v4"
    const val CH_QIYAM = "ch_qiyam_v4"
    const val CH_ADHKAR = "ch_adhkar_v4"

    /** The name, description and importance of one of the eight channels. */
    private fun spec(base: String): Triple<Int, Int, Int> = when (base) {
        CH_ADHAN -> Triple(R.string.channel_adhan, R.string.channel_adhan_desc, NotificationManager.IMPORTANCE_HIGH)
        CH_SALLATI -> Triple(R.string.channel_sallati, R.string.channel_sallati_desc, NotificationManager.IMPORTANCE_HIGH)
        CH_IQAMA -> Triple(R.string.channel_iqama, R.string.channel_iqama_desc, NotificationManager.IMPORTANCE_HIGH)
        CH_REMINDERS -> Triple(R.string.channel_reminders, R.string.channel_reminders_desc, NotificationManager.IMPORTANCE_HIGH)
        CH_SALAWAT -> Triple(R.string.channel_salawat, R.string.channel_salawat_desc, NotificationManager.IMPORTANCE_DEFAULT)
        CH_DUA -> Triple(R.string.channel_dua, R.string.channel_dua_desc, NotificationManager.IMPORTANCE_DEFAULT)
        CH_QIYAM -> Triple(R.string.channel_qiyam, R.string.channel_qiyam_desc, NotificationManager.IMPORTANCE_HIGH)
        else -> Triple(R.string.channel_adhkar, R.string.channel_adhkar_desc, NotificationManager.IMPORTANCE_DEFAULT)
    }

    /** The four alert types the user can choose from, in the order he listed them. */
    /**
     * His rule for the four types: the ring, alarm and media types all carry the alarm's behaviour,
     * so silent and vibrate do not silence a prayer alert, and the notification type keeps its own
     * behaviour, so the phone's silent state still quiets it. How loud each one comes out is its
     * own channel's level, applied by [levelOf].
     */
    fun usageOf(stream: Int): Int = when (stream) {
        0, 1, 2 -> AudioAttributes.USAGE_ALARM
        else -> AudioAttributes.USAGE_NOTIFICATION
    }

    /**
     * How loud the chosen type comes out, as its own channel's level over that channel's maximum:
     * the ring slider governs the ring type, the media slider the media type, the alarm slider the
     * alarm type. The notification type is not scaled, because it already plays on its own stream.
     */
    fun levelOf(context: android.content.Context): Float {
        val chosen = Prefs(context).alertStream
        if (chosen >= 3) return 1f
        val audio = context.getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager
            ?: return 1f
        val stream = streamOf(chosen)
        val max = runCatching { audio.getStreamMaxVolume(stream) }.getOrDefault(0)
        if (max <= 0) return 1f
        val now = runCatching { audio.getStreamVolume(stream) }.getOrDefault(max)
        return (now.toFloat() / max).coerceIn(0f, 1f)
    }

    /** The audio attributes for the chosen alert type, so playback follows the setting. */
    fun attributesOf(context: android.content.Context): AudioAttributes = AudioAttributes.Builder()
        .setUsage(usageOf(Prefs(context).alertStream))
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /**
     * What a notification channel's own sound is played as. Always the alarm usage, never the
     * ringtone usage: a channel whose sound is classed as a ringtone is muted the moment the phone
     * is on silent or vibrate, which is how an alert could vibrate with no sound at all. The alarm
     * usage is the one Android keeps audible in silent mode, and these are prayer alerts.
     */
    fun channelAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /** The legacy stream that matches the chosen alert type, for the pre-O focus request. */
    fun streamOf(stream: Int): Int = when (stream) {
        0 -> android.media.AudioManager.STREAM_RING
        1 -> android.media.AudioManager.STREAM_ALARM
        2 -> android.media.AudioManager.STREAM_MUSIC
        // The stream the chosen type's own level is read from: the notification type keeps its own
        // stream and its own behaviour, the other three read their level from their own channel
        // while playing with the alarm's behaviour.
        else -> android.media.AudioManager.STREAM_NOTIFICATION
    }

    /**
     * Android fixes a channel's sound and usage when it is created, and on O and later the sound on
     * a notification itself is ignored: only the channel's sound plays. So both the chosen alert
     * type and the chosen sound are part of the channel id, and a new choice gets a channel of its
     * own instead of silently keeping the old one. That is what made a picked sound change nothing.
     */
    fun channelOf(base: String, stream: Int, soundId: String): String =
        base + "_" + stream.coerceIn(0, 3) + "_" + Integer.toHexString(soundId.hashCode())

    /** The channel this alert belongs on, rebuilt when the sound he chose for it has changed. */
    fun channelFor(context: Context, base: String, soundId: String): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return base
        val nm = context.getSystemService(NotificationManager::class.java) ?: return base
        val wanted = SoundStore.uri(context, SoundStore.safeId(context, soundId))
        val existing = nm.getNotificationChannel(base)
        if (existing != null && existing.sound == wanted) return base
        // Android will not change a channel's sound, so the channel is replaced under the same id.
        if (existing != null) nm.deleteNotificationChannel(base)
        val (nameRes, descRes, importance) = spec(base)
        val channel = NotificationChannel(base, context.getString(nameRes), importance).apply {
            description = context.getString(descRes)
            // Channels stay silent here too; the app plays the sound itself.

        }
        nm.createNotificationChannel(channel)
        return base
    }

    const val ID_ADHAN = 1001
    const val ID_REMINDER = 1002
    const val ID_IQAMA = 1003
    const val ID_SALAWAT = 1004
    const val ID_ADHKAR = 1004
    const val ID_LEAD = 1005
    const val ID_ONGOING = 1010

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val prefs = Prefs(context)

        // The channels of the older scheme are removed: they were created without a sound on some
        // installs and Android would never let them sound afterwards.
        for (old in listOf(
            "ch_adhan", "ch_sallati", "ch_iqama", "ch_reminders",
            "ch_salawat", "ch_dua", "ch_qiyam", "ch_adhkar",
            // The v2 channels were created with the ringtone usage, which silent mode mutes.
            "ch_adhan_v2", "ch_sallati_v2", "ch_iqama_v2", "ch_reminders_v2",
            "ch_salawat_v2", "ch_dua_v2", "ch_qiyam_v2", "ch_adhkar_v2",
            // The v3 channels played their sound through the shade, which cut it short.
            "ch_adhan_v3", "ch_sallati_v3", "ch_iqama_v3", "ch_reminders_v3",
            "ch_salawat_v3", "ch_dua_v3", "ch_qiyam_v3", "ch_adhkar_v3"
        )) {
            runCatching { nm.deleteNotificationChannel(old) }
        }
        for (old in nm.notificationChannels) {
            if (old.id.startsWith("adhan_") || old.id.startsWith("reminder_") || old.id.startsWith("adhkar_") ||
                old.id == "adhan" || old.id == "reminder" || old.id == "adhkar"
            ) runCatching { nm.deleteNotificationChannel(old.id) }
        }

        // Every channel is created here with its sound already set and an importance that makes
        // sound. A sound-bearing channel is never created silent.
        runCatching {
            val manager = context.getSystemService(android.app.NotificationManager::class.java)
            if (manager != null && manager.getNotificationChannel(CH_QUIET) == null) {
                manager.createNotificationChannel(
                    android.app.NotificationChannel(
                        CH_QUIET,
                        context.getString(R.string.channel_quiet),
                        android.app.NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        setSound(null, null)
                        enableVibration(false)
                        description = context.getString(R.string.channel_quiet_desc)
                    }
                )
            }
        }
        for (base in listOf(CH_ADHAN, CH_SALLATI, CH_IQAMA, CH_REMINDERS, CH_SALAWAT, CH_DUA, CH_QIYAM, CH_ADHKAR)) {
            val (nameRes, descRes, importance) = spec(base)
            val soundId = when (base) {
                CH_ADHAN -> prefs.soundOther
                CH_SALLATI -> prefs.soundPrePrayer
                CH_IQAMA -> prefs.soundIqama
                CH_REMINDERS -> prefs.soundGeneral
                CH_SALAWAT -> prefs.soundSalawat
                CH_DUA -> prefs.soundDua
                CH_QIYAM -> prefs.soundQiyam
                else -> prefs.soundAdhkar
            }
            val channel = NotificationChannel(base, context.getString(nameRes), importance).apply {
                description = context.getString(descRes)
                // Every channel is silent on purpose. The sound of an alert belongs to the app's
                // own player now, not to the shade: a channel sound is stopped the moment the shade
                // is pulled down, which is exactly what cut the salawat short.
                setSound(null, null)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            runCatching { nm.createNotificationChannel(channel) }
        }
    }

    /**
     * Why a notification might arrive silently even though the app asked for its sound: Do Not
     * Disturb, or the volume of the alert type he chose. Null when nothing is in the way.
     */
    fun mutedReason(context: Context): String? {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val filter = runCatching { nm.currentInterruptionFilter }
                .getOrDefault(NotificationManager.INTERRUPTION_FILTER_ALL)
            if (filter != NotificationManager.INTERRUPTION_FILTER_ALL) {
                return context.getString(R.string.muted_dnd)
            }
        }
        val am = context.getSystemService(android.media.AudioManager::class.java) ?: return null
        if (runCatching { am.ringerMode }.getOrDefault(android.media.AudioManager.RINGER_MODE_NORMAL) !=
            android.media.AudioManager.RINGER_MODE_NORMAL
        ) return context.getString(R.string.muted_silent)
        val stream = streamOf(Prefs(context).alertStream)
        val volume = runCatching { am.getStreamVolume(stream) }.getOrDefault(1)
        if (volume == 0) return context.getString(R.string.muted_volume)
        return null
    }

    /**
     * The colour the shade takes from the app: the accent in the mode in use. Android paints the
     * app name and the tint behind the small icon with it; the small icon itself stays a mask the
     * system tints white, and nothing an app does changes that.
     */
    private fun accentColor(context: Context): Int =
        androidx.core.content.ContextCompat.getColor(
            context,
            if ((context.resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            ) Prefs(context).accent.colorResDark else Prefs(context).accent.colorRes
        )

    /**
     * The one line a notification carries. His rule for the shade: two lines only — the app name and
     * the time the system draws, then this one line — so the alert and the message travel together
     * and the clock time closes it: «العصر - حان وقت الاذان | 2:48 م».
     */
    fun line(context: Context, alert: String, message: String, time: String? = null): String =
        if (time.isNullOrBlank()) context.getString(R.string.notif_line_plain, alert, message)
        else context.getString(R.string.notif_line, alert, message, time)

    fun adhanServiceNotification(context: Context, prayer: Prayer, atText: String): Notification {
        val fullScreen = PendingIntent.getActivity(
            context, 40,
            AdhanActivity.intent(context, prayer.name, atText),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = line(
            context, Prayer.displayLabel(context, prayer),
            context.getString(R.string.notif_adhan_now), atText
        )
        return NotificationCompat.Builder(context, CH_ADHAN)
            .setSmallIcon(R.drawable.ic_stat_rafiq)
            .setColor(accentColor(context))
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(fullScreen)
            .setFullScreenIntent(fullScreen, true)
            .build()
    }

    /** The ringing alarm: silent itself, because the alarm screen plays the reminder's own tone. */
    fun alarmNotification(
        context: Context,
        id: Int,
        line: String,
        fullScreen: PendingIntent
    ) {
        // Swipeable unless he turned the lock on himself; the alarm screen takes it away when it ends.
        val lock = Prefs(context).notifLockDismiss
        val notification = NotificationCompat.Builder(context, CH_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_rafiq)
            .setColor(accentColor(context))
            .setContentText(line)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(lock)
            .setAutoCancel(!lock)
            .setSilent(true)
            .setContentIntent(fullScreen)
            .setFullScreenIntent(fullScreen, true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    /**
     * A plain notification that takes itself away again: at [cancelAt] when that is given, otherwise
     * the delay he set after an alert has rung. [soundId] is null for a silent one.
     */
    /** The notification an alert carries while the app plays its sound. Silent, by design. */
    fun alertNotification(context: Context, id: Int, channel: String, line: String): Notification {
        val lock = Prefs(context).notifLockDismiss
        val open = PendingIntent.getActivity(
            context, 60 + id, com.abobakerahmed.rafiq.ui.MainActivity.intent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_rafiq)
            .setColor(accentColor(context))
            .setContentText(line)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(lock)
            .setAutoCancel(!lock)
            .setSilent(true)
            .setContentIntent(open)
            .build()
    }

    fun simpleNotification(
        context: Context,
        channel: String,
        id: Int,
        line: String,
        soundId: String?,
        cancelAt: Long? = null,
        expandTo: String? = null
    ) {
        val lock = Prefs(context).notifLockDismiss
        val soundUri: Uri? = soundId?.let { SoundStore.uri(context, it) }
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_rafiq)
            .setColor(accentColor(context))
            .setContentText(line)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(lock)
            .setAutoCancel(!lock)
        // Only the dua after the adhan gets a second form: closed, the shade shows its one line;
        // pulled open, the whole dua, with the system's own expand and collapse control beside it.
        if (expandTo != null) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(expandTo))
        }
        if (soundUri != null) {
            builder.setSound(soundUri, streamOf(Prefs(context).alertStream))
        }
        runCatching {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        }
        if (cancelAt != null) {
            NotifCancel.scheduleAt(context, id, cancelAt)
        } else {
            NotifCancel.schedule(context, id, Prefs(context).notifAfterMinutes)
        }
    }
}
