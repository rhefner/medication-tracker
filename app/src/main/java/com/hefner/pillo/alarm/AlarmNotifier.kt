package com.hefner.pillo.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.hefner.pillo.R
import com.hefner.pillo.data.MedicationEntity
import com.hefner.pillo.domain.DoseAction

/** Builds and posts the full-screen medication alarm notification. */
object AlarmNotifier {

    /**
     * Base id for the alarm channel. The channel's sound is immutable after creation,
     * so *custom* sounds get their own per-sound channel (pillo_alarms_custom_<sha256
     * prefix of the uri>). SHA-256 (not String.hashCode) so distinct sounds cannot
     * collide onto one channel and inherit the first sound forever; the base default
     * channel is never deleted.
     */
    const val CHANNEL_ID = "pillo_alarms_v2"

    /** Separate, quieter channel for low-stock refill reminders (no alarm sound). */
    const val REFILL_CHANNEL_ID = "pillo_refills"

    /**
     * Idempotent, additive eager creation of the alarm + refill channels, called
     * from PilloApp.onCreate so channels deleted in system settings are recreated
     * at process start. Deliberately does NOT prune custom-sound channels (the
     * per-post ensureChannel path owns that); the lazy paths remain as fallback.
     */
    fun ensureChannels(context: Context) {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        if (mgr.notificationChannels?.any { it.id == CHANNEL_ID } != true) {
            mgr.createNotificationChannel(buildAlarmChannel(CHANNEL_ID, null))
        }
        if (mgr.notificationChannels?.any { it.id == REFILL_CHANNEL_ID } != true) {
            mgr.createNotificationChannel(
                NotificationChannel(
                    REFILL_CHANNEL_ID,
                    "Refill reminders",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Notifies when a medication's stock drops to its refill threshold"
                },
            )
        }
    }

    private const val CUSTOM_CHANNEL_PREFIX = "pillo_alarms_custom_"

    /**
     * ux44 issue 4 (accessibility, high): ONE definition for every alarm channel, so
     * the eager and lazy paths cannot drift. A channel with no `usage=ALARM` audio
     * attributes is treated by the system as ordinary notification audio: it does not
     * cross the media ringer / DND the way a real alarm does, and with no alarm-class
     * sound there is nothing audible for a blind or off-device user when the poster
     * itself is blocked (Android 14+ restricts `USE_FULL_SCREEN_INTENT`, so the poster
     * is no longer guaranteed anywhere — the notification is the only guaranteed
     * surface). Both the channel AND the notification therefore declare CATEGORY_ALARM.
     */
    private fun buildAlarmChannel(id: String, sound: Uri?): NotificationChannel =
        NotificationChannel(id, "Medication alarms", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Rings until a dose is taken, skipped or snoozed"
            setSound(
                sound
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                alarmAudioAttributes,
            )
            enableVibration(true)
            vibrationEffect = VibrationEffect.createWaveform(longArrayOf(0, 500, 800, 500), 0)
            // Heads-up + bypasses do-not-disturb, exactly what a medication alarm needs.
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }


    private fun sha256Prefix(s: String): String =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(16)

    private val alarmAudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun notifId(medId: Long): Int = (medId and 0x7FFFFFFL).toInt()

    /**
     * Channel id for a given sound uri: the base v2 channel for the system default,
     * or a per-sound variant keyed on a SHA-256 prefix of the uri, so a user-changed
     * custom sound takes effect (channel sound is immutable) and distinct sounds can
     * never collide onto one shared channel.
     */
    fun channelIdFor(soundUri: String?): String =
        if (soundUri.isNullOrBlank()) CHANNEL_ID
        else CUSTOM_CHANNEL_PREFIX + sha256Prefix(soundUri)

    private fun ensureChannel(context: Context, soundUri: String?) {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        val id = channelIdFor(soundUri)
        // Drop ONLY obsolete custom-sound channels so the new sound plays. The base
        // pillo_alarms_v2 channel is never deleted — deleting it while a custom URI
        // is set used to leave the app with only a broken-sound channel, unrecoverable
        // even by reboot.
        mgr.notificationChannels
            ?.filter { it.id.startsWith(CUSTOM_CHANNEL_PREFIX) && it.id != id }
            ?.forEach { runCatching { mgr.deleteNotificationChannel(it.id) } }
        if (mgr.notificationChannels?.any { it.id == id } == true) return
        mgr.createNotificationChannel(
            buildAlarmChannel(id, soundUri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }),
        )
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
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(
                if (snoozed) context.getString(R.string.notification_title_snoozed, med.name)
                else context.getString(R.string.notification_title, med.name),
            )
            .setContentText(dose.ifBlank { context.getString(R.string.notification_tap_action) })
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(dose.ifBlank { context.getString(R.string.notification_tap_action) }
                        .let { "$it — take it, skip it, or snooze it" }),
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // ux44 issue 4 (accessibility, high): heads-up + an alarm-usage sound +
            // vibration, so a user who is NOT in front of the phone (screen off, in a
            // pocket, or using TalkBack) still gets an audible and visual ring even
            // when the poster cannot be raised.
            .setSound(
                sound
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioManager.STREAM_ALARM,
            )
            .setVibrate(longArrayOf(0, 500, 800, 500))
            .setShowWhen(true)
            // ux44 issue 1 (usability, sev5): Android 14+ no longer grants
            // USE_FULL_SCREEN_INTENT by default for a non-system app, and the system
            // silently DROPS the intent, so the poster alone can never be the ring
            // surface. The notification keeps the full-screen intent as an accelerator
            // and stands on its own when it is blocked.
            .setFullScreenIntent(pi, true)
            // Not auto-cancel and ongoing: swiping the notification must not silently
            // kill the only re-fire path. It is dismissed via AlarmNotifier.cancel().
            .setAutoCancel(false)
            .setOngoing(true)
            .setContentIntent(pi)

        if (sound != null) {
            // NOTE: on API 26+ the CHANNEL owns the sound; this per-notification
            // setSound is effectively ignored. The (per-sound) channel id above is
            // what actually carries the custom sound — kept only as a legacy hint.
            @Suppress("DEPRECATION")
            builder.setSound(sound, AudioAttributes.USAGE_ALARM)
        }
        NotificationManagerCompat.from(context).run {
            if (areNotificationsEnabled()) {
                // Quick actions: log the dose straight from the notification (Pillo's
                // most-used flow). Broadcasts back into AlarmReceiver.ACTION_QUICK_LOG.
                fun quick(action: DoseAction): PendingIntent {
                    val i = Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_QUICK_LOG)
                        .putExtra(AlarmReceiver.EXTRA_MED_ID, med.id)
                        .putExtra(AlarmReceiver.EXTRA_SLOT, slotMillis)
                        .putExtra(AlarmReceiver.EXTRA_KIND, action.name)
                    return PendingIntent.getBroadcast(
                        context,
                        (med.id.toString() + action.name + slotMillis).hashCode(),
                        i,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                }
                builder.addAction(
                    R.drawable.ic_stat_check,
                    context.getString(R.string.notification_action_take),
                    quick(DoseAction.TAKEN),
                )
                builder.addAction(
                    R.drawable.ic_stat_skip,
                    context.getString(R.string.notification_action_skip),
                    quick(DoseAction.SKIPPED),
                )
                notify(notifId(med.id), builder.build())
            }
        }
    }

    /**
     * Posts a low-stock refill reminder (one per medication, replacing the previous
     * refill notification for that med). The id is offset into a separate range so
     * it can never collide with the alarm notification ids derived from medId.
     */
    fun showRefill(context: Context, medName: String, stock: Int) {
        ensureRefillChannel(context)
        val notification = NotificationCompat.Builder(context, REFILL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_pill)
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
