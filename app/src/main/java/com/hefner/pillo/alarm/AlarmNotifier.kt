package com.hefner.pillo.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.hefner.pillo.R
import com.hefner.pillo.data.MedicationEntity

/** Builds and posts the full-screen medication alarm notification. */
object AlarmNotifier {

    const val CHANNEL_ID = "pillo_alarms"

    /** Separate, quieter channel for low-stock refill reminders (no alarm sound). */
    const val REFILL_CHANNEL_ID = "pillo_refills"

    private fun notifId(medId: Long): Int = (medId and 0x7FFFFFFL).toInt()

    fun ensureChannel(context: Context) {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Medication alarms",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Rings until a dose is taken, skipped or snoozed"
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            enableVibration(true)
        }
        mgr.createNotificationChannel(channel)
    }

    fun ensureRefillChannel(context: Context) {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            REFILL_CHANNEL_ID,
            "Refill reminders",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Notifies when a medication's stock drops to its refill threshold"
        }
        mgr.createNotificationChannel(channel)
    }

    fun contentIntent(context: Context, medId: Long, slotMillis: Long): PendingIntent =
        PendingIntent.getActivity(
            context,
            notifId(medId),
            Intent(context, AlarmActivity::class.java).apply {
                putExtra(AlarmReceiver.EXTRA_MED_ID, medId)
                putExtra(AlarmReceiver.EXTRA_SLOT, slotMillis)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun show(context: Context, med: MedicationEntity, slotMillis: Long, snoozed: Boolean) {
        ensureChannel(context)
        val pi = contentIntent(context, med.id, slotMillis)
        val dose = buildString {
            if (med.strength.isNotBlank()) append(med.strength)
            if (med.amount.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(med.amount)
            }
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(if (snoozed) "Still time for ${med.name}" else "Medication time: ${med.name}")
            .setContentText(dose.ifBlank { "Tap to take, skip or snooze" })
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(dose.ifBlank { "Tap to take, skip or snooze" }),
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            // Not auto-cancel and ongoing: swiping the notification must not silently
            // kill the only re-fire path. It is dismissed via AlarmNotifier.cancel().
            .setAutoCancel(false)
            .setOngoing(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()
        NotificationManagerCompat.from(context).notify(notifId(med.id), notification)
    }

    /**
     * Posts a low-stock refill reminder (one per medication, replacing the previous
     * refill notification for that med). The id is offset into a separate range so
     * it can never collide with the alarm notification ids derived from medId.
     */
    fun showRefill(context: Context, medName: String, stock: Int) {
        ensureRefillChannel(context)
        val notification = NotificationCompat.Builder(context, REFILL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Refill $medName")
            .setContentText("$stock left — time to reorder")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(
            (medName.hashCode() and 0x7FFFFFFF) or 0x10000000,
            notification,
        )
    }

    fun cancel(context: Context, medId: Long) {
        NotificationManagerCompat.from(context).cancel(notifId(medId))
    }
}
