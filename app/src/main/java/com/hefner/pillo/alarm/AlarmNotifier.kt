package com.hefner.pillo.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.hefner.pillo.R
import com.hefner.pillo.data.MedicationEntity

/** Builds and posts the full-screen medication alarm notification. */
object AlarmNotifier {

    /**
     * Base id for the alarm channel. The channel's sound is immutable after creation,
     * so the *effective* channel id is versioned per sound uri (pillo_alarms_v2,
     * pillo_alarms_v2_<hash>); older channels are deleted when the sound changes.
     */
    const val CHANNEL_ID = "pillo_alarms_v2"

    /** Separate, quieter channel for low-stock refill reminders (no alarm sound). */
    const val REFILL_CHANNEL_ID = "pillo_refills"

    private const val CHANNEL_PREFIX = "pillo_alarms"

    private val alarmAudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun notifId(medId: Long): Int = (medId and 0x7FFFFFFL).toInt()

    /**
     * Channel id for a given sound uri: the base v2 channel for the system default,
     * or a per-sound variant so a user-changed custom sound actually takes effect
     * (setSound on an existing channel is ignored by the framework).
     */
    fun channelIdFor(soundUri: String?): String =
        if (soundUri.isNullOrBlank()) CHANNEL_ID
        else "$CHANNEL_PREFIX" + "_v2_" + soundUri.hashCode().toString(16)

    private fun ensureChannel(context: Context, soundUri: String?) {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        val id = channelIdFor(soundUri)
        // Drop alarm channels bound to a different sound so the new sound plays.
        mgr.notificationChannels
            ?.filter { it.id.startsWith(CHANNEL_PREFIX) && it.id != id }
            ?.forEach { runCatching { mgr.deleteNotificationChannel(it.id) } }
        if (mgr.notificationChannels?.any { it.id == id } == true) return
        val custom = soundUri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val channel = NotificationChannel(
            id,
            "Medication alarms",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Rings until a dose is taken, skipped or snoozed"
            setSound(
                custom
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                alarmAudioAttributes,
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

    /**
     * [soundUri] is the user-selected custom alarm sound (""/null = system default).
     * It is applied to BOTH the (versioned) channel and the notification builder, so
     * the background notify path honours the Settings "alarm sound" picker.
     */
    fun show(context: Context, med: MedicationEntity, slotMillis: Long, snoozed: Boolean, soundUri: String? = null) {
        ensureChannel(context, soundUri)
        val channel = channelIdFor(soundUri)
        val pi = contentIntent(context, med.id, slotMillis)
        val dose = buildString {
            if (med.strength.isNotBlank()) append(med.strength)
            if (med.amount.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(med.amount)
            }
        }
        val sound = soundUri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val builder = NotificationCompat.Builder(context, channel)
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
        if (sound != null) {
            // Channel (versioned per sound uri) carries the USAGE_ALARM attributes;
            // the per-notification sound is honored on O+ alongside the channel.
            @Suppress("DEPRECATION")
            builder.setSound(sound, AudioAttributes.USAGE_ALARM)
        }
        NotificationManagerCompat.from(context).notify(notifId(med.id), builder.build())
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
