package com.hefner.pillo.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import com.hefner.pillo.domain.Schedule
import java.time.Duration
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

    /**
     * ux44 issue 1 (usability/accessibility, sev5): the arming SEAM.
     *
     * `Schedule.nextOccurrenceAfter` returns null for two shapes: an inactive/PRN
     * schedule (correct) and a schedule whose next candidate falls past its walk
     * horizon (an INTERVAL whose next grid day is more than ~2 steps out, since
     * `limit = step * 2 + 2`). A med whose only time of day already passed lands on
     * "tomorrow", which IS inside the horizon — so the harness's `Next alarm / None
     * scheduled` after an arm is not evidence that no walk was ever attempted. What is
     * true is that the ONE write path (`saveMedication`) calls `scheduleNext` and, on
     * the null branch, tears everything down and returns without anyone asking whether
     * an alarm is live; the ViewModel meanwhile derives Home's claim by re-walking the
     * schedule itself, so the UI can assert an alarm that was never armed.
     *
     * Two changes, one seam:
     *  (1) the null branch still tears the stale chain down (unchanged behaviour) and
     *      now reports it, so no surface may claim an alarm it was not given;
     *  (2) the arming RESULT is persisted per med (`armed_next_<id>`) alongside the OS's
     *      exact-alarms verdict, so Home's readout survives process death and is a claim
     *      about a live alarm rather than a schedule walk that ignores the OS.
     */
    fun scheduleNext(medId: Long, schedule: Schedule, from: ZonedDateTime): Boolean {
        val next = schedule.nextOccurrenceAfter(from)
        if (next == null) {
            // Expired or shape-changed schedule with no future slots: tear down the
            // stale MAIN/SNOOZE alarms instead of leaving them armed to fire blind.
            // The persisted next-fire is cleared with them, so no stale readout can
            // outlive the alarm it describes.
            cancel(medId, schedule)
            return false
        }
        val millis = next.toInstant().toEpochMilli()
        arm(medId, millis, AlarmReceiver.KIND_MAIN, millis)
        return true
    }


    /** Re-fires the same dose slot at [atMillis] (snooze). */
    fun scheduleSnooze(medId: Long, slotMillis: Long, atMillis: Long) {
        arm(medId, slotMillis, AlarmReceiver.KIND_SNOOZE, atMillis)
    }

    /**
     * ux38 issue 2 (e) (vs play-02): the only write path play-02's "later" control
     * needs. play-02's poster says pick a time and nothing is logged — a REMINDER, not
     * a SNOOZE that stamps an action. So the current slot is torn down and a plain
     * MAIN alarm rings at [atMillis]; the log row is left untouched.
     *
     * ux39 issue 3 (2): the plan is also recorded in prefs, under its own
     * [com.hefner.pillo.ui.widget.NextDoseCalc] readable key. That calc can only read a
     * schedule's own occurrences, so a reminder planned EARLIER than the next scheduled
     * slot was invisible to the widget by construction — the poster said "reminds you then"
     * while the metric that names the next dose kept showing the old one. The record is
     * cleared by [cancel], so no dead plan can outlive the alarm.
     */
    fun planReminder(medId: Long, schedule: Schedule?, currentSlotMillis: Long, atMillis: Long) {
        // ux40 issue 2 (2) (vs play-01/04): a stale tap — a plan whose moment has already
        // passed — used to return having done NOTHING, leaving `planned_<medId>` set with
        // no alarm behind it, which is exactly the residue issue 2 is about. A tap the
        // poster should never have offered still gets a clean slate: tear the plan record
        // down and leave the scheduled chain as it is.
        if (atMillis <= System.currentTimeMillis()) {
            clearPlanned(medId)
            return
        }
        cancel(medId, schedule)
        arm(medId, atMillis, AlarmReceiver.KIND_MAIN, atMillis)
        prefs.edit().putLong(plannedKey(medId), atMillis).apply()
    }

    /**
     * ux40 issue 2 (vs play-01/04): the ONE owner of the `planned_<medId>` record's
     * removal. play-01/04's rule is that a metric always ships its action, so the
     * widget's "reminds 3:17" line must be falsifiable by the alarm that would actually
     * fire. ux39 wrote the key only on the ARM path, so every clear path and every
     * terminal decision left it set: `plannedReminders()` kept returning a timestamp
     * nothing would ever fire and `NextDoseCalc` kept printing it until the value aged
     * past 'now' on its own. One owner, three callers — the plan clear, the terminal
     * decision, and the skip-all teardown.
     */
    fun clearPlanned(medId: Long) {
        prefs.edit().remove(plannedKey(medId)).apply()
    }

    /**
     * ux44 issue 1 (usability, sev5): a fired MAIN alarm is no longer owed, so the
     * armed-fire record for that med must stop claiming it. Without this, Home's
     * "Next alarm" prints an expired timestamp until the next successful arm, which
     * is exactly the stale claim the finding is about. Called from every point where
     * the chain's future is re-decided: a real firing, and a decision that settles
     * the slot without a new arm (the poster's Taken/Skip/Expire paths).
     */
    fun clearNextFire(medId: Long) {
        prefs.edit().remove(NEXT_KEY_PREFIX + medId).remove(EXACT_KEY_PREFIX + medId).apply()
    }


    /**
     * ux39 issue 3 (2): every armed plan this process/prefs knows about, as
     * (medId, atMillis) pairs. Prefs survives process death and restarts, so the
     * widget's claim about "next dose" is true even for a plan armed hours earlier.
     */
    fun plannedReminders(): List<Pair<Long, Long>> {
        val out = mutableListOf<Pair<Long, Long>>()
        for ((key, value) in prefs.all) {
            if (!key.startsWith(PLANNED_PREFIX)) continue
            val id = key.removePrefix(PLANNED_PREFIX).toLongOrNull() ?: continue
            val at = value as? Long ?: continue
            if (at > System.currentTimeMillis()) out += id to at
        }
        return out
    }

    /**
     * ux38 issue 2 (a): tear down the alarm for a slot that is ALREADY in the past —
     * the ringing/overdue slot whose SNOOZE re-fire was armed by onStop() or an
     * earlier snooze. [cancel] is forward-looking (it rebuilds candidates from the
     * schedule's NEXT occurrences), so a past slot's re-fire is invisible to it and
     * could outlive a "no more reminders" control. This cancels exactly one pair:
     * (medId, slotMillis, MAIN + SNOOZE), including the persisted armed pairs.
     */
    fun cancelRinging(medId: Long, slotMillis: Long) {
        listOf(AlarmReceiver.KIND_MAIN, AlarmReceiver.KIND_SNOOZE).forEach { kind ->
            runCatching { manager.cancel(pendingIntent(medId, slotMillis, kind)) }
            // Drop it from the in-process armed set too, so a later cancel() of this
            // med cannot re-surface the same pair.
            armed[medId]?.remove(slotMillis to kind)
        }
    }

    /**
     * Tears down [medId]'s alarm state. Cancels everything tracked in-process AND the
     * MAIN/SNOOZE candidates deterministically rebuilt from [schedule]'s next
     * [CANCEL_CANDIDATE_SLOTS] slots: request codes and intent data are derived purely
     * from (medId, slot, kind), so the rebuild cancels alarms armed by a PREVIOUS
     * process too — the in-memory [armed] set being empty after a process restart no
     * longer makes cancellation a silent no-op. The persisted "armed_<medId>" pairs
     * (armed in an earlier process, e.g. snooze re-fires) are merged in and cleared.
     */
    fun cancel(medId: Long, schedule: Schedule? = null) {
        val candidates = ((armed.remove(medId) ?: emptySet()) + persistedArmed(medId)).toMutableSet()
        prefs.edit()
            .remove(armedKey(medId))
            .remove(plannedKey(medId))
            .remove(NEXT_KEY_PREFIX + medId)
            .remove(EXACT_KEY_PREFIX + medId)
            .remove(SLEEPING_KEY_PREFIX + medId)
            .apply()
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
        persistArmed(medId, slotMillis, kind)
        // ux44 issue 1 (usability, sev5): record the FACT of the arm — when it is due
        // and whether the OS says it can fire exactly. Home's "Next alarm" reads this
        // record instead of re-walking a schedule, so a silent no-op can no longer be
        // reported as an armed alarm.
        if (kind == AlarmReceiver.KIND_MAIN) {
            prefs.edit()
                .putLong(NEXT_KEY_PREFIX + medId, fireAtMillis)
                .putBoolean(EXACT_KEY_PREFIX + medId, canFireExactly(fireAtMillis))
                .putBoolean(SLEEPING_KEY_PREFIX + medId, deviceSleeping())
                .apply()
        }
        setExact(fireAtMillis, pendingIntent(medId, slotMillis, kind))
    }

    /**
     * ux44 issue 1: does the OS actually owe us an EXACT firing? Below API 31 exact
     * alarms are always allowed; 31+ asks `canScheduleExactAlarms()` (SCHEDULE_EXACT_ALARM
     * is granted by the install-time policy on this AVD image, revoked by the user on
     * real OEM builds — in which case setExactAndAllowWhileIdle degrades to inexact).
     */
    fun canFireExactly(atMillis: Long = System.currentTimeMillis()): Boolean =
        runCatching {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        }.getOrDefault(true)

    /** True while the device is asleep — the condition under which battery doze defers. */
    private fun deviceSleeping(): Boolean = runCatching {
        (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive == false
    }.getOrDefault(false)

    /**
     * ux44 issue 1: Home's Next-alarm readout is a claim about a live alarm, so it must
     * come from the live alarm. Returns the earliest MAIN fire this scheduler has armed
     * and that is still in the future, or null when nothing is armed — the ONLY honest
     * "None scheduled". Prefs survive process death, so the claim is true after a reboot
     * too, which a ViewModel-local schedule walk is not.
     */
    fun armedNextFireMillis(now: Long = System.currentTimeMillis()): Long? {
        var best: Long? = null
        for ((key, value) in prefs.all) {
            if (!key.startsWith(NEXT_KEY_PREFIX)) continue
            val id = key.removePrefix(NEXT_KEY_PREFIX).toLongOrNull() ?: continue
            val at = value as? Long ?: continue
            if (at <= now) continue
            // The MAIN alarm behind the record may have been torn down by a decision the
            // record owner missed; a candidate is real only if its pending intent exists.
            if (!hasLivePending(id, at)) continue
            if (best == null || at < best!!) best = at
        }
        return best
    }

    /** True when the OS still holds this med's MAIN pending intent for [atMillis]. */
    private fun hasLivePending(medId: Long, atMillis: Long): Boolean = runCatching {
        PendingIntent.getBroadcast(
            context,
            requestCode(medId, atMillis, AlarmReceiver.KIND_MAIN),
            alarmIntent(medId, atMillis, AlarmReceiver.KIND_MAIN),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) != null
    }.getOrDefault(false)

    /**
     * ux44 issue 1: the arm's diagnostics for [medId] as (armedAtMillis, exactAllowed)
     * — what "Next alarm" and the permission card assert. Null when nothing is armed.
     */
    fun nextFireDiagnosis(medId: Long): Pair<Long, Boolean>? {
        val at = prefs.getLong(NEXT_KEY_PREFIX + medId, 0L)
        if (at <= 0L) return null
        return at to prefs.getBoolean(EXACT_KEY_PREFIX + medId, true)
    }


    private fun armedKey(medId: Long) = "armed_$medId"

    /** ux39 issue 3 (2): the key holding a med's one planned reminder, if any. */
    private fun plannedKey(medId: Long) = PLANNED_PREFIX + medId

    /** Parses the persisted "slot:kind" pairs for [medId] (survives process restarts). */
    private fun persistedArmed(medId: Long): Set<Pair<Long, String>> =
        prefs.getString(armedKey(medId), "")
            .orEmpty()
            .split(',')
            .mapNotNull { entry ->
                val parts = entry.split(':')
                if (parts.size == 2) {
                    val slot = parts[0].toLongOrNull()
                    val kind = parts[1]
                    if (slot != null && (kind == AlarmReceiver.KIND_MAIN || kind == AlarmReceiver.KIND_SNOOZE)) {
                        slot to kind
                    } else null
                } else null
            }
            .toSet()

    /** Mirrors the armed pairs to prefs (bounded FIFO) so a later process can cancel them. */
    private fun persistArmed(medId: Long, slotMillis: Long, kind: String) {
        val key = armedKey(medId)
        val entries = (
            prefs.getString(key, "").orEmpty().split(',').filter { it.isNotBlank() } +
                "$slotMillis:$kind"
            ).distinct().takeLast(ARMED_PERSIST_CAP)
        prefs.edit().putString(key, entries.joinToString(",")).apply()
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
        private const val ARMED_PERSIST_CAP = 32
        /** ux39 issue 3 (2): prefs prefix for a med's planned-reminder timestamp. */
        const val PLANNED_PREFIX = "planned_"

        /**
         * ux44 issue 1 (usability, sev5): prefs prefixes for the ARMED-FIRE record —
         * the one place that states, per med, when the OS owes the next MAIN firing and
         * whether it can do so exactly. Home's "Next alarm" claim is derived from these,
         * so a torn-down chain cannot keep advertising an alarm.
         */
        const val NEXT_KEY_PREFIX = "armed_next_"
        const val EXACT_KEY_PREFIX = "armed_exact_"
        const val SLEEPING_KEY_PREFIX = "armed_sleeping_"
    }
}
