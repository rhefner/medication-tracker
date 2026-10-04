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

    /** Persists the chain-keeper's last armed timestamp across processes/restarts. */
    private val prefs = context.applicationContext
        .getSharedPreferences("pillo_alarms", Context.MODE_PRIVATE)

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

    /**
     * Tears down [medId]'s alarm state. Cancels everything tracked in-process AND the
     * MAIN/SNOOZE candidates deterministically rebuilt from [schedule]'s next
     * [CANCEL_CANDIDATE_SLOTS] slots: request codes and intent data are derived purely
     * from (medId, slot, kind), so the rebuild cancels alarms armed by a PREVIOUS
     * process too — the in-memory [armed] set being empty after a process restart no
     * longer makes cancellation a silent no-op.
     */
    fun cancel(medId: Long, schedule: Schedule? = null) {
        val candidates = (armed.remove(medId) ?: emptySet()).toMutableSet()
        if (schedule != null) {
            var cursor = ZonedDateTime.now()
            repeat(CANCEL_CANDIDATE_SLOTS) {
                val next = schedule.nextOccurrenceAfter(cursor) ?: return@repeat
                val millis = next.toInstant().toEpochMilli()
                candidates += millis to AlarmReceiver.KIND_MAIN
                candidates += millis to AlarmReceiver.KIND_SNOOZE
                cursor = next
            }
        }
        candidates.forEach { (slot, kind) ->
            runCatching { manager.cancel(pendingIntent(medId, slot, kind)) }
        }
    }

    /**
     * Daily "chain keeper": ONE exact 24h tick that re-runs the full reschedule pass,
     * so a chain that died silently is revived within a day.
     *
     * Re-arms ONLY when the keeper is not armed any more (first arm, the tick already
     * fired, or the alarm was dropped) or the last arm is >23h old. A still-armed,
     * fresh keeper is left untouched — re-arms from boot / timezone / TIME_SET / the
     * tick itself can no longer slide the horizon forward indefinitely, which is how
     * the old "cancel + setRepeating at now+24h on every re-arm" starved itself.
     */
    fun scheduleChainKeeper() {
        val now = System.currentTimeMillis()
        val lastArmed = prefs.getLong(KEY_KEEPER_ARMED_AT, 0L)
        runCatching {
            val existing = PendingIntent.getBroadcast(
                context,
                CHAIN_KEEPER_REQUEST,
                chainKeeperIntent(),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            // Already armed and less than 23h old: the horizon is intact, do not slide it.
            if (existing != null && now - lastArmed < CHAIN_KEEPER_FRESH_WINDOW_MILLIS) return@runCatching
            // Gone, or armed too long ago to have survived: replace with one fresh tick.
            existing?.let { runCatching { manager.cancel(it) } }
            val pi = PendingIntent.getBroadcast(
                context,
                CHAIN_KEEPER_REQUEST,
                chainKeeperIntent(),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            prefs.edit().putLong(KEY_KEEPER_ARMED_AT, now).apply()
            setExact(now + CHAIN_KEEPER_TICK_MILLIS, pi)
        }
    }

    private fun chainKeeperIntent(): Intent =
        Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_CHAIN_KEEPER
            data = Uri.parse("pillo://alarm/chain-keeper")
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
        private const val CHAIN_KEEPER_TICK_MILLIS = 24L * 60L * 60_000L
        private const val CHAIN_KEEPER_FRESH_WINDOW_MILLIS = 23L * 60L * 60_000L
        private const val KEY_KEEPER_ARMED_AT = "keeper_armed_at"
        private const val CANCEL_CANDIDATE_SLOTS = 4
    }
}
