package com.hefner.pillo.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.hefner.pillo.PilloApp
import com.hefner.pillo.domain.DoseAction
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZonedDateTime

/**
 * Fires when a scheduled (or snoozed) alarm goes off: posts the full-screen alarm
 * notification and arms the next occurrence. Stale/duplicate firings are dropped.
 *
 * Self-healing: the next occurrence is armed BEFORE the notification is posted, and
 * any exception during handling logs a warning and schedules a safety re-arm at
 * now+5min, so a single bad firing can never silently end the alarm chain.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CHAIN_KEEPER) {
            // Daily watchdog. goAsync + scope keeps the process alive while the
            // re-arm pass runs; the NEXT 24h tick is armed from THIS tick first
            // (before the full restartAlarms pass), so the watchdog chain renews
            // itself instead of sliding its horizon on every incidental re-arm.
            val pending = goAsync()
            alarmScope(context).launch {
                runCatching {
                    val app = PilloApp.get()
                    if (app != null) {
                        app.container.scheduler.scheduleChainKeeper()
                        app.restartAlarms()
                    } else {
                        AlarmScheduler(context).scheduleChainKeeper()
                    }
                }.onFailure {
                    Log.w(TAG, "chain-keeper watchdog pass failed; next tick still armed", it)
                }
                pending.finish()
            }
            return
        }
        if (intent.action != ACTION_ALARM && intent.action != ACTION_QUICK_LOG) return
        // Quick-log actions (Take/Skip buttons on the dose notification): log the dose,
        // cancel the notification, arm the next occurrence — no full-screen activity.
        if (intent.action == ACTION_QUICK_LOG) {
            val qMedId = intent.getLongExtra(EXTRA_MED_ID, -1L)
            val qSlot = intent.getLongExtra(EXTRA_SLOT, -1L)
            val qAction = intent.getStringExtra(EXTRA_KIND) // TAKEN or SKIPPED
            if (qMedId <= 0 || qAction == null) return
            val qPending = goAsync()
            alarmScope(context).launch {
                try {
                    val app = PilloApp.get()
                    if (app != null && qSlot >= 0) {
                        val med = app.container.repository.getEntity(qMedId)
                        if (med != null) {
                            app.container.repository.logDose(med.toDomain(), qSlot, DoseAction.valueOf(qAction))
                            AlarmNotifier.cancel(context, qMedId)
                            app.container.scheduler.scheduleNext(qMedId, med.toDomain().schedule, ZonedDateTime.now())
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "quick-log failed", e)
                }
                qPending.finish()
            }
            return
        }
        val medId = intent.getLongExtra(EXTRA_MED_ID, -1L)
        if (medId <= 0) return
        val slot = intent.getLongExtra(EXTRA_SLOT, 0L)
        val kind = intent.getStringExtra(EXTRA_KIND) ?: KIND_MAIN

        val pending = goAsync()
        val scope = alarmScope(context)
        scope.launch {
            try {
                handle(context, medId, slot, kind)
            } catch (e: Exception) {
                // Never crash the receiver — but never swallow silently either: log it
                // and re-arm a safety firing in 5 minutes so the chain survives this one.
                Log.w(TAG, "alarm handling failed for med $medId; safety re-arm in 5 min", e)
                runCatching {
                    AlarmScheduler(context).scheduleSnooze(
                        medId, slot, System.currentTimeMillis() + SAFETY_REARM_MILLIS,
                    )
                }
            } finally {
                pending.finish()
            }
        }
    }

    /**
     * Scope for receiver work: the app-wide scope when the process is warm, else a
     * fresh IO scope. Both carry a SupervisorJob + CoroutineExceptionHandler so a
     * failure inside a launched coroutine is logged instead of killing the process
     * (a receiver running before DataStore/Room has warmed can otherwise trigger a
     * crash-retry loop on every TIME_SET/TIMEZONE_CHANGED dispatch).
     */
    private fun alarmScope(context: Context): CoroutineScope {
        val handler = CoroutineExceptionHandler { _, e ->
            Log.w(TAG, "alarm coroutine failed; handled without crash", e)
        }
        return PilloApp.get()?.container?.scope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO + handler)
    }

    private suspend fun handle(context: Context, medId: Long, slot: Long, kind: String) {
        val container = PilloApp.get()?.container ?: return
        val entity = container.repository.getEntity(medId) ?: return
        if (!entity.active) return
        val schedule = entity.toSchedule()
        val soundUri = container.settings.snapshot.alarmSoundUri

        // "Already handled" applies to MAIN and SNOOZE firings alike: if this slot was
        // already TERMINALLY logged (TAKEN/SKIPPED/EXPIRED — e.g. taken from the app
        // while the alarm was queued), drop the re-fire. A SNOOZED row must NOT count:
        // it is the honest-history record of the user snoozing, and the whole point of
        // the snooze is to re-notify later.
        val handled = container.repository.findLog(medId, slot)?.let { it.action != "SNOOZED" } == true

        if (kind == KIND_SNOOZE) {
            // Re-fire the same dose; the next scheduled dose was already armed.
            if (!handled) {
                AlarmNotifier.show(context, entity, slot, snoozed = true, soundUri = soundUri)
            }
            return
        }

        val now = ZonedDateTime.now()
        val slotDate = Instant.ofEpochMilli(slot).atZone(now.zone).toLocalDate()
        // Freshness compares the armed instant against the slot grid over a THREE-DAY
        // window (slotDate-1 .. slotDate+1) instead of an exact/±2h match on one day:
        // travelling east/west more than ~2h (or across the dateline) shifts the
        // same-day grid more than the old tolerance allowed, which silently dropped
        // legitimate firings and let scheduleNext re-anchor away from them.
        val fresh = (-1L..1L).any { dayOffset ->
            val date = slotDate.plusDays(dayOffset)
            schedule.occurrencesOn(date).any {
                kotlin.math.abs(it.atZone(now.zone).toInstant().toEpochMilli() - slot) <= STALENESS_TOLERANCE_MILLIS
            }
        }

        // Arm the chain FIRST: whatever happens while notifying, the next occurrence
        // is already armed (and the onReceive catch re-arms even if this throws).
        val rearmed = container.scheduler.scheduleNext(medId, schedule, now)
        if (fresh && !handled) {
            AlarmNotifier.show(context, entity, slot, snoozed = false, soundUri = soundUri)
        } else if (!rearmed) {
            // ux44 issue 1 (usability, sev5): a stale or already-decided firing with
            // nothing behind it for tomorrow. Home must not keep advertising the slot
            // that just fired, so the armed-fire record goes away instead of ageing
            // into a permanent "Due in ..." that never resolves.
            container.scheduler.clearNextFire(medId)
        }
    }

    companion object {
        const val ACTION_ALARM = "pillo.action.ALARM"
        const val ACTION_QUICK_LOG = "pillo.action.QUICK_LOG"
        const val ACTION_CHAIN_KEEPER = "pillo.action.CHAIN_KEEPER"
        const val EXTRA_MED_ID = "pillo.extra.MED_ID"
        const val EXTRA_SLOT = "pillo.extra.SLOT"
        const val EXTRA_KIND = "pillo.extra.KIND"
        const val KIND_MAIN = "MAIN"
        const val KIND_SNOOZE = "SNOOZE"
        private const val TAG = "PilloAlarm"
        private const val SAFETY_REARM_MILLIS = 5 * 60_000L
        // Half-day tolerance: comfortably wider than any real UTC-offset shift, so no
        // legitimate travel/timezone firing is "stale"; the 3-day date window keeps
        // clock-jitter false-positives out.
        private const val STALENESS_TOLERANCE_MILLIS = 12 * 60 * 60_000L
    }
}
