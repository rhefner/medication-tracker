package com.hefner.pillo.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.hefner.pillo.PilloApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZonedDateTime

/**
 * Fires when a scheduled (or snoozed) alarm goes off: posts the full-screen alarm
 * notification and arms the next occurrence. Stale/duplicate firings are dropped.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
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
            } catch (_: Exception) {
                // Never crash the receiver; the next alarm will still be armed by the app.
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

        // "Already handled" applies to MAIN and SNOOZE firings alike: if this slot was
        // already logged (e.g. taken from the app while the alarm was queued), drop the
        // re-fire. For the MAIN path we also arm the next occurrence before returning.
        val handled = container.repository.findLog(medId, slot) != null

        if (kind == KIND_SNOOZE) {
            // Re-fire the same dose; the next scheduled dose was already armed.
            if (!handled) {
                AlarmNotifier.show(context, entity, slot, snoozed = true)
            }
            return
        }

        val now = ZonedDateTime.now()
        val slotDate = Instant.ofEpochMilli(slot).atZone(now.zone).toLocalDate()
        val stillScheduled = schedule.occurrencesOn(slotDate)
            .any { it.atZone(now.zone).toInstant().toEpochMilli() == slot }
        if (!stillScheduled) {
            // Schedule changed since this alarm was armed; drop it and arm the current next.
            container.scheduler.scheduleNext(medId, schedule, now)
            return
        }
        if (handled) {
            // Already handled (e.g. taken from the app while the alarm was queued).
            container.scheduler.scheduleNext(medId, schedule, now)
            return
        }
        AlarmNotifier.show(context, entity, slot, snoozed = false)
        container.scheduler.scheduleNext(medId, schedule, now)
    }

    companion object {
        const val ACTION_ALARM = "pillo.action.ALARM"
        const val EXTRA_MED_ID = "pillo.extra.MED_ID"
        const val EXTRA_SLOT = "pillo.extra.SLOT"
        const val EXTRA_KIND = "pillo.extra.KIND"
        const val KIND_MAIN = "MAIN"
        const val KIND_SNOOZE = "SNOOZE"
    }
}
