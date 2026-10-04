package com.hefner.pillo.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.hefner.pillo.domain.Schedule
import java.time.ZonedDateTime

/**
 * Schedules exact alarms. One pending MAIN alarm per medication (the next occurrence),
 * plus short-lived SNOOZE alarms that re-fire the same slot.
 */
class AlarmScheduler(private val context: Context) {

    private val manager: AlarmManager get() = context.getSystemService(AlarmManager::class.java)

    fun alarmIntent(medId: Long, slotMillis: Long, kind: String): Intent =
        Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_ALARM
            putExtra(AlarmReceiver.EXTRA_MED_ID, medId)
            putExtra(AlarmReceiver.EXTRA_SLOT, slotMillis)
            putExtra(AlarmReceiver.EXTRA_KIND, kind)
            // Unique data makes the PendingIntent distinguishable per (med, slot, kind).
            data = Uri.parse("pillo://alarm/$medId/$slotMillis/$kind")
        }

    private fun pendingIntent(medId: Long, slotMillis: Long, kind: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode(medId, slotMillis, kind),
            alarmIntent(medId, slotMillis, kind),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun requestCode(medId: Long, slotMillis: Long, kind: String): Int =
        (((medId * 1_000_003L) + slotMillis / 60_000L) + kind.hashCode()).toInt() and 0x3FFFFFFF

    /** Schedules the next occurrence strictly after [from]; cancels if none. */
    fun scheduleNext(medId: Long, schedule: Schedule, from: ZonedDateTime) {
        val next = schedule.nextOccurrenceAfter(from) ?: return
        setExact(next.toInstant().toEpochMilli(), pendingIntent(medId, next.toInstant().toEpochMilli(), AlarmReceiver.KIND_MAIN))
    }

    /** Re-fires the same dose slot at [atMillis] (snooze). */
    fun scheduleSnooze(medId: Long, slotMillis: Long, atMillis: Long) {
        setExact(atMillis, pendingIntent(medId, slotMillis, AlarmReceiver.KIND_SNOOZE))
    }

    private fun setExact(atMillis: Long, pi: PendingIntent) {
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        if (canExact) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        }
    }
}
