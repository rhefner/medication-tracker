package com.hefner.pillo.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.hefner.pillo.PilloApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.abs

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
            // Daily watchdog: re-arms every chain that may have died silently.
            runCatching { PilloApp.get()?.restartAlarms() }
            return
        }
        if (intent.action != ACTION_ALARM) return
        val medId = intent.getLongExtra(EXTRA_MED_ID, -1L)
        if (medId <= 0) return
        val slot = intent.getLongExtra(EXTRA_SLOT, 0L)
        val kind = intent.getStringExtra(EXTRA_KIND) ?: KIND_MAIN

        val pending = goAsync()
        val scope = PilloApp.get()?.container?.scope ?: CoroutineScope(Dispatchers.IO)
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

    private suspend fun handle(context: Context, medId: Long, slot: Long, kind: String) {
        val container = PilloApp.get()?.container ?: return
        val entity = container.repository.getEntity(medId) ?: return
        if (!entity.active) return
        val schedule = entity.toSchedule()
        val soundUri = container.settings.snapshot.alarmSoundUri

        // "Already handled" applies to MAIN and SNOOZE firings alike: if this slot was
        // already logged (e.g. taken from the app while the alarm was queued), drop the
        // re-fire.
        val handled = container.repository.findLog(medId, slot) != null

        if (kind == KIND_SNOOZE) {
            // Re-fire the same dose; the next scheduled dose was already armed.
            if (!handled) {
                AlarmNotifier.show(context, entity, slot, snoozed = true, soundUri = soundUri)
            }
            return
        }

        val now = ZonedDateTime.now()
        val slotDate = Instant.ofEpochMilli(slot).atZone(now.zone).toLocalDate()
        // Freshness uses a ±2h tolerance window instead of an exact-millis match, so a
        // DST shift or a mid-day timezone change does not drop the firing as "stale".
        val fresh = schedule.occurrencesOn(slotDate).any {
            abs(it.atZone(now.zone).toInstant().toEpochMilli() - slot) <= STALENESS_TOLERANCE_MILLIS
        }

        // Arm the chain FIRST: whatever happens while notifying, the next occurrence
        // is already armed (and the onReceive catch re-arms even if this throws).
        container.scheduler.scheduleNext(medId, schedule, now)
        if (fresh && !handled) {
            AlarmNotifier.show(context, entity, slot, snoozed = false, soundUri = soundUri)
        }
    }

    companion object {
        const val ACTION_ALARM = "pillo.action.ALARM"
        const val ACTION_CHAIN_KEEPER = "pillo.action.CHAIN_KEEPER"
        const val EXTRA_MED_ID = "pillo.extra.MED_ID"
        const val EXTRA_SLOT = "pillo.extra.SLOT"
        const val EXTRA_KIND = "pillo.extra.KIND"
        const val KIND_MAIN = "MAIN"
        const val KIND_SNOOZE = "SNOOZE"
        private const val TAG = "PilloAlarm"
        private const val SAFETY_REARM_MILLIS = 5 * 60_000L
        private const val STALENESS_TOLERANCE_MILLIS = 2 * 60 * 60_000L
    }
}
