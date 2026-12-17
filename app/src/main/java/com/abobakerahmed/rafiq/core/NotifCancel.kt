package com.abobakerahmed.rafiq.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat

/**
 * Takes a notification away when its alert is over.
 *
 * A notification is cancelled by the app itself, at the moment the adhan, the alarm or the alert
 * has finished plus the delay he set — not by waiting for him to swipe it. The alarm is exact and
 * does one thing, so nothing stays running in the background.
 */
object NotifCancel {

    const val ACTION = "com.abobakerahmed.rafiq.CANCEL_NOTIFICATION"
    const val EXTRA_ID = "notif_id"

    private fun intent(context: Context, id: Int): PendingIntent {
        val intent = Intent(context, NotifCancelReceiver::class.java).apply {
            action = ACTION
            putExtra(EXTRA_ID, id)
        }
        return PendingIntent.getBroadcast(
            context, 5000 + id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Cancels the notification [id] [minutes] from now, or straight away when the delay is zero. */
    fun schedule(context: Context, id: Int, minutes: Int) {
        val am = context.getSystemService(AlarmManager::class.java)
        if (minutes <= 0 || am == null) {
            cancelNow(context, id)
            return
        }
        val at = System.currentTimeMillis() + minutes * 60_000L
        val pi = intent(context, id)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }

    /** Cancels the notification [id] at a stated moment, used when that moment is already known. */
    fun scheduleAt(context: Context, id: Int, at: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        if (at <= System.currentTimeMillis()) {
            cancelNow(context, id)
            return
        }
        val pi = intent(context, id)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }

    /** Drops any cancel still waiting for [id], so a re-posted notification is not taken away early. */
    fun forget(context: Context, id: Int) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        runCatching { am.cancel(intent(context, id)) }
    }

    fun cancelNow(context: Context, id: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(id) }
        forget(context, id)
    }
}

/** Fires when a notification's time is up and takes it off the shade. */
class NotifCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(NotifCancel.EXTRA_ID, -1)
        if (id >= 0) NotifCancel.cancelNow(context, id)
    }
}
