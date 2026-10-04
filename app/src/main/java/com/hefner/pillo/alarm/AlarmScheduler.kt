package com.hefner.pillo.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.hefner.pillo.domain.Schedule
import java.util.concurrent.ConcurrentHashMap
import java.time.ZonedDateTime

/**
 * Schedules exact alarms. One pending MAIN alarm per medication (the next occurrence),
 * plus short-lived SNOOZE alarms that re-fire the same slot. Armed slots are tracked
 * per medication so [cancel] can tear a med's whole alarm state down on delete/disable.
 */
class AlarmScheduler(private val context: Context) {

    private val manager: AlarmManager get() = context.getSystemService(AlarmManager::class.java)

    /** medId -> (slotMillis, kind) pairs armed during this process lifetime. */
    private val armed = ConcurrentHashMap<Long, MutableSet<Pair<Long, String>>>()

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
        arm(medId, next.toInstant().toEpochMilli(), AlarmReceiver.KIND_MAIN, next.toInstant().toEpochMilli())
    }

    /** Re-fires the same dose slot at [atMillis] (snooze). */
    fun scheduleSnooze(medId: Long, slotMillis: Long, atMillis: Long) {
        arm(medId, slotMillis, AlarmReceiver.KIND_SNOOZE, atMillis)
    }

    /** Cancels every armed MAIN/SNOOZE alarm tracked for [medId]. */
    fun cancel(medId: Long) {
        val slots = armed.remove(medId) ?: return
        slots.forEach { (slot, kind) ->
            runCatching { manager.cancel(pendingIntent(medId, slot, kind)) }
        }
    }

    /**
     * Daily "chain keeper": a 24h repeating inexact alarm that re-runs the full
     * reschedule pass, so a chain that died silently is revived within a day.
     */
    fun scheduleChainKeeper() {
        val pi = PendingIntent.getBroadcast(
            context,
            CHAIN_KEEPER_REQUEST,
            Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_CHAIN_KEEPER
                data = Uri.parse("pillo://alarm/chain-keeper")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            manager.cancel(pi) // never stack duplicates on re-arm
            manager.setRepeating(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + CHAIN_KEEPER_PERIOD_MILLIS,
                CHAIN_KEEPER_PERIOD_MILLIS,
                pi,
            )
        }
    }

    private fun arm(medId: Long, slotMillis: Long, kind: String, fireAtMillis: Long) {
        armed.getOrPut(medId) { ConcurrentHashMap.newKeySet() }.add(slotMillis to kind)
        setExact(fireAtMillis, pendingIntent(medId, slotMillis, kind))
    }

    private fun setExact(atMillis: Long, pi: PendingIntent) {
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        if (canExact) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        }
    }

    companion object {
        private const val CHAIN_KEEPER_REQUEST = 0x5AC0
        private const val CHAIN_KEEPER_PERIOD_MILLIS = 24L * 60L * 60_000L
    }
}
