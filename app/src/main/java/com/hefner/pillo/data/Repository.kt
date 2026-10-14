package com.hefner.pillo.data

import android.content.Context
import androidx.room.withTransaction
import com.hefner.pillo.alarm.AlarmNotifier
import com.hefner.pillo.alarm.AlarmScheduler
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.LogKinds
import com.hefner.pillo.domain.UxDecision
import com.hefner.pillo.domain.DoseLog
import com.hefner.pillo.domain.Medication
import com.hefner.pillo.domain.PrnDedup
import com.hefner.pillo.domain.StockLogic
import com.hefner.pillo.ui.widget.refreshNextDoseWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.ZonedDateTime
import kotlin.math.ceil

class Repository(
    private val db: PilloDatabase,
    context: Context,
    private val scheduler: AlarmScheduler,
    @Suppress("unused") private val scope: CoroutineScope,
    private val settings: SettingsStore,
) {
    private val context: Context = context.applicationContext
    private val dao: PilloDao = db.dao()

    fun observeActiveMeds(): Flow<List<Medication>> =
        dao.observeActiveMeds().map { list -> list.map { it.toDomain() } }

    fun observeAllMeds(): Flow<List<Medication>> =
        dao.observeAllMeds().map { list -> list.map { it.toDomain() } }

    fun observeLogsSince(sinceMillis: Long): Flow<List<DoseLog>> =
        dao.observeLogsSince(sinceMillis).map { list -> list.map { it.toDomain() } }

    suspend fun getMed(id: Long): Medication? = dao.getMed(id)?.toDomain()

    suspend fun getEntity(id: Long): MedicationEntity? = dao.getMed(id)

    suspend fun findLog(medId: Long, slotMillis: Long): DoseLogEntity? = dao.findLog(medId, slotMillis)

    /** One-shot snapshot reads for the CSV export (point-in-time, not an observable stream).
     *  Ordered by name so export column/row order is byte-stable across runs. */
    suspend fun getAllMeds(): List<Medication> = dao.getAllMedsOrdered().map { it.toDomain() }

    suspend fun getAllLogs(): List<DoseLog> = dao.getAllLogs().map { it.toDomain() }

    suspend fun findMedByName(name: String): MedicationEntity? = dao.findMedByName(name)

    /**
     * CSV import batch: runs INSIDE one DB transaction (all-or-nothing — a bad row
     * rolls the whole import back instead of leaving a half-imported DB). Med rows
     * upsert by name (REPLACE on the autoGenerate PK); log rows whose med column
     * matches no current med (e.g. exported 'med#<id>' rows) are counted as
     * unmatched/skipped, not silently dropped. Returns (meds, logs, unmatchedLogs).
     */
    suspend fun importAll(
        medRows: List<List<String>>,
        logRows: List<List<String>>,
    ): Triple<Int, Int, Int> = db.withTransaction {
        var meds = 0
        var logs = 0
        var unmatched = 0
        // N+1 fix (iter18 R3): preload the med map ONCE instead of a per-row
        // findMedByName; kept fresh (put on upsert) so log rows referencing a
        // just-imported med still resolve.
        val medMap = HashMap(dao.getAllMedsOrdered().associateBy { it.name })
        for (r in medRows) {
            if (r.size < 7) { unmatched++; continue }
            val existing = medMap[r[0]]
            val entity = if (existing != null) {
                existing.copy(
                    strength = r[1], amount = r[2],
                    active = r[3].toBoolean(), scheduleType = r[4],
                    stockCount = r[5].toIntOrNull() ?: existing.stockCount,
                    refillThreshold = r[6].toIntOrNull() ?: existing.refillThreshold,
                )
            } else {
                MedicationEntity(
                    name = r[0], strength = r[1], amount = r[2],
                    active = r[3].toBoolean(), scheduleType = r[4],
                    stockCount = r[5].toIntOrNull() ?: 0,
                    refillThreshold = r[6].toIntOrNull() ?: 5,
                )
            }
            val insertedId = dao.upsertMed(entity)
            // Keep the map fresh; a newly inserted med's entity carries id=0 —
            // re-key with the DB-assigned id so log rows get the real medId.
            medMap[entity.name] = entity.copy(id = insertedId)
            meds++
        }
        for (r in logRows) {
            if (r.size < 5) { unmatched++; continue }
            val med = medMap[r[2]]
            if (med == null) {
                unmatched++
                continue
            }
            dao.insertLog(
                DoseLogEntity(
                    medId = med.id, medName = med.name, scheduledAt = r[0].toLongOrNull() ?: continue,
                    actionAt = r[1].toLongOrNull() ?: continue, action = r[3], prn = r[4].toBoolean(),
                ),
            )
            logs++
        }
        Triple(meds, logs, unmatched)
    }

    /**
     * ux37 issue 6: the honest past-dose entry. History is the only place a user can
     * say "I took that three days ago", so it must write a real row:
     *  - one TAKEN log keyed on the picked slot (so Undo/CSV/adherence-by-day all work);
     *  - stock is decremented exactly like any other take, so the bottle stays truthful;
     *  - NO scheduler.scheduleNext — a back-fill describes the past and must not
     *    re-anchor the medication's forward schedule;
     *  - the log is derived as back-dated (see [LogKinds]), which is what keeps the
     *    streak honest while still showing the dose in History and the calendar badge.
     * Returns (written, stockAfter) like logDose, so the caller can report honestly.
     */
    suspend fun logManualPastDose(
        medId: Long,
        slotMillis: Long,
        actionAtMillis: Long,
    ): Pair<Boolean, Int?> {
        val containerMed = getMed(medId) ?: return false to null
        val (written, stockAfter) = db.withTransaction {
            if (dao.findLog(medId, slotMillis) != null) {
                return@withTransaction Triple(false, null, null)
            }
            dao.insertLog(
                DoseLogEntity(
                    medId = medId,
                    medName = containerMed.name,
                    scheduledAt = slotMillis,
                    actionAt = actionAtMillis,
                    action = DoseAction.TAKEN.name,
                    prn = false,
                ),
            )
            var after: Int? = null
            if (containerMed.stockTrackingEnabled) {
                val entity = dao.getMed(medId)
                val oldStock = entity?.stockCount ?: containerMed.stockCount
                val newStock = StockLogic.decrementOnTaken(true, containerMed.amount, oldStock)
                dao.updateStock(medId, newStock)
                after = newStock
            }
            Triple(true, null, after)
        }
        // Deliberately NO scheduler.scheduleNext(...) — a past-dated entry must not
        // move the med's future alarms. Widget refresh only.
        if (written) refreshNextDoseWidgets(context)
        return written to stockAfter
    }

    /**
     * Reverts a dose action (undo). Works for scheduled AND PRN logs.
     * Returns true only when a log row was actually deleted; false = nothing to undo.
     * A successful undo refreshes the next-dose widget so it stops showing the
     * undone slot.
     *
     * ux42 issue 1 (vs play-04) — the back-dated rule, decided once HERE: a manual row
     * is a late MEMORIZATION of a dose taken days ago, not this app's stock movement.
     * The row's stock effect is deliberately permanent, so undo must not reverse it:
     * restoring `ceil(units)` for a row that was never the reason stock moved is what
     * made the toast say "stock restored" about a day that already spent its decrement.
     * What undoing such a row claims is "the log is gone" (the streak/day marker reverts),
     * never the bottle. Scheduled/PRN rows move stock on write, so they reverse on undo.
     */
    suspend fun undoDose(medId: Long, slotMillis: Long): UndoOutcome {
        if (slotMillis < 0) return UndoOutcome(UndoOutcome.NOTHING, null)
        val result = db.withTransaction {
            val log = dao.findLog(medId, slotMillis) ?: return@withTransaction null
            dao.deleteLogFor(medId, slotMillis)
            if (log.action == DoseAction.TAKEN.name &&
                !LogKinds.isBackdated(log.scheduledAt, log.actionAt, log.prn)
            ) {
                val med = dao.getMed(medId)
                if (med != null && med.stockTrackingEnabled) {
                    val restore = ceil(StockLogic.parseDoseUnits(med.amount)).toInt().coerceAtLeast(1)
                    dao.updateStock(medId, med.stockCount + restore)
                }
            }
            // ux42 issue 1 (vs play-04): report the row's KIND alongside the outcome so
            // every surface's sentence is decided at the write, not in UI prose. A
            // manual (back-dated) row keeps its stock effect permanently by the rule
            // above, so its undo must not claim the bottle moved.
            // `manual` is derived from the row's own timestamps (v2 has no column), so
            // the derived flag is the same decision isBackdated makes above; naming it
            // here keeps the sentence tied to the row rather than the UI.
            UndoOutcome(UndoOutcome.REVERTED, LogKinds.isBackdated(log.scheduledAt, log.actionAt, log.prn))
        } ?: return UndoOutcome(UndoOutcome.NOTHING, null)
        refreshNextDoseWidgets(context)
        return result
    }

    companion object {
        /** Undo outcomes with the row kind attached (ux42 issue 1). */
        data class UndoOutcome(val state: Int, val manualRow: Boolean?) {
            companion object {
                const val NOTHING = 0
                const val REVERTED = 1
            }
        }

        /**
         * The app's ONE undo sentence (ux42 issue 1, vs play-04). The row kind decides
         * whether the stock claim is part of it: a manual (back-dated) row's decrement was
         * spent days ago and stays spent, so saying "stock restored" about that row is the
         * loop's own lie-shape — the word must not appear next to a row that was never the
         * reason the bottle moved. Every surface calls this instead of composing prose.
         */
        fun undoOutcomeText(outcome: UndoOutcome): String = when {
            outcome.state != UndoOutcome.REVERTED -> "Nothing to undo"
            // ux52 (DC-03, runs/iter1/critics/delight.json): the old manual-row
            // line ended in a passive parenthetical — "(that take was logged
            // after the day)" — harness-speak, noun-'take', blame-shaped. One
            // active clause, same facts.
            outcome.manualRow == true -> "Entry reverted - late entry removed, stock unchanged"
            else -> "Entry reverted - stock restored"
        }
    }

    /**
     * Inserts or updates a medication. An active med gets its next alarm (re)armed;
     * a disabled/PRN med has its armed alarms and pinned notification torn down,
     * so a stale alarm can never fire-and-no-op after the schedule went away.
     */
    suspend fun saveMedication(entity: MedicationEntity) {
        val saved = db.withTransaction {
            val id = dao.upsertMed(entity)
            entity.copy(id = id)
        }
        if (saved.active && saved.toSchedule().isActive()) {
            scheduler.scheduleNext(saved.id, saved.toSchedule(), ZonedDateTime.now())
        } else {
            scheduler.cancel(saved.id, saved.toSchedule())
            AlarmNotifier.cancel(context, saved.id)
        }
        refreshNextDoseWidgets(context)
    }

    /** Deletes the row and tears down its armed alarms + pinned notification. */
    suspend fun deleteMedication(id: Long) {
        val schedule = db.withTransaction {
            val entity = dao.getMed(id) ?: return@withTransaction null
            dao.deleteMed(id)
            entity.toSchedule()
        }
        if (schedule != null) {
            scheduler.cancel(id, schedule)
            AlarmNotifier.cancel(context, id)
        }
        refreshNextDoseWidgets(context)
    }

    suspend fun setStock(id: Long, stock: Int) = dao.updateStock(id, stock)

    /**
     * Records a dose action. For scheduled slots [slotMillis] is the slot's epoch millis;
     * for PRN self-logs the log is keyed on [actionAtMillis] (scheduledAt mirrors the
     * action instant, so every PRN dose is unique per action).
     * Taking a scheduled (or PRN) dose decrements stock when tracking is enabled.
     * Returns (written, stockAfter): written=false when the write was deduped
     * (existing slot log / PRN double-tap inside the dedup window); stockAfter is
     * the post-decrement count when tracking is on and a TAKEN dose decremented
     * stock, else null (ux33 F8 — the snackbar reads this to say "N left").
     */
    suspend fun logDose(
        med: Medication,
        slotMillis: Long,
        action: DoseAction,
        prn: Boolean = false,
        actionAtMillis: Long = System.currentTimeMillis(),
    ): Pair<Boolean, Int?> {
        // Dedup guard: a slot that already has a log (e.g. alarm re-fire after the
        // user already acted in-app) must never produce a second log row. The whole
        // read -> insert -> stock-decrement sequence runs in ONE DB transaction, so
        // two concurrent writers (alarm re-fire + in-app tap) can never both observe
        // "no log yet" and double-decrement the stock.
        val (written, refill, stockAfter) = db.withTransaction {
            if (!prn && slotMillis >= 0 && dao.findLog(med.id, slotMillis) != null) {
                return@withTransaction Triple(false, null, null)
            }
            // PRN double-tap guard: a second PRN log for the same med inside the dedup
            // window (e.g. an accidental double-tap, or screen-off re-tap) is dropped so
            // stock and adherence are not drained twice for one dose.
            if (prn) {
                val last = dao.lastPrnLog(med.id)?.actionAt
                if (PrnDedup.isDuplicate(last, actionAtMillis, PrnDedup.WINDOW_MILLIS)) {
                    return@withTransaction Triple(false, null, null)
                }
            }
            dao.insertLog(
                DoseLogEntity(
                    medId = med.id,
                    medName = med.name,
                    scheduledAt = if (prn) actionAtMillis else slotMillis,
                    actionAt = actionAtMillis,
                    action = action.name,
                    prn = prn,
                ),
            )
            // ux33 F8: the snackbar reports the honest post-decrement count, taken
            // from the SAME fresh read as the refill check (never re-decremented).
            var stockAfter: Int? = null
            val refillAfter = if (action == DoseAction.TAKEN && med.stockTrackingEnabled) {
                // Read the stock fresh (the domain `med` snapshot can be stale) so the
                // refill notification fires exactly once, on the crossing event only.
                val entity = dao.getMed(med.id)
                val oldStock = entity?.stockCount ?: med.stockCount
                val newStock = StockLogic.decrementOnTaken(true, med.amount, oldStock)
                dao.updateStock(med.id, newStock)
                stockAfter = newStock
                if (oldStock > med.refillThreshold && newStock <= med.refillThreshold) {
                    newStock
                } else {
                    null
                }
            } else {
                null
            }
            Triple(true, refillAfter, stockAfter)
        }
        if (refill != null) AlarmNotifier.showRefill(context, med.name, refill)
        if (!prn) scheduler.scheduleNext(med.id, med.schedule, ZonedDateTime.now())
        if (written) refreshNextDoseWidgets(context)
        return written to stockAfter
    }

    /**
     * Rearms every active medication. If the most recent occurrence is ≤4 h in the past
     * and was never logged, it is caught up honestly: ≤45 min overdue the alarm rings
     * immediately (device was off / app updated); older than that a MISSED (SKIPPED)
     * log row is written so the slot is accounted in History/Adherence instead of
     * vanishing, and the chain simply re-anchors from now.
     */
    suspend fun rescheduleAllAndFireMissed(now: ZonedDateTime) {
        val nowMillis = now.toInstant().toEpochMilli()
        // ux40 issue 6 (1) (vs play-05): these were literals. The loop's headline promise
        // (the alarm survives reboot / exact alarms) lands on exactly this seam, and the
        // suite read 70 tests without ever asserting them. They now resolve through the
        // SAME constants UxDecision.bootDecision decides with, so the runtime and the
        // assertions cannot drift apart — behaviour is unchanged, the seam is the one
        // that changed.
        val catchUpWindow = UxDecision.CATCH_UP_WINDOW_MILLIS
        val missedGuard = UxDecision.MISSED_GUARD_MILLIS
        for (entity in dao.getAllMeds()) {
            if (!entity.active) continue
            val med = entity.toDomain()
            if (!med.schedule.isActive()) continue
            val prev = med.schedule.previousOccurrence(now)
            if (prev != null) {
                val slot = prev.toInstant().toEpochMilli()
                val overdueFor = nowMillis - slot
                // ux41 issue 1 (vs play-05): `logged` was hoisted out of the condition so
                // the REAL logged input reaches the decision. The gate used to short-circuit
                // `findLog(...) == null` inside the `if` and then hard-wire `logged = false`,
                // so bootDecision's "logged outranks everything" rule never saw true from
                // this path — the boot decision was jointly decided by the tested function
                // and an untested outer condition. Now the decision is called for every
                // med with an overdue slot inside catch-up, exactly like the Ux40DecisionTest
                // rows; the non-logged behaviour of the branches below is unchanged.
                val logged = dao.findLog(entity.id, slot) != null
                if (overdueFor > missedGuard && overdueFor <= catchUpWindow) {
                    // The decision itself is the tested function, not arithmetic here.
                    if (UxDecision.bootDecision(slot, nowMillis, logged = logged) ==
                        UxDecision.BootAction.RING
                    ) {
                        AlarmNotifier.show(context, entity, slot, snoozed = false, soundUri = settings.snapshot.alarmSoundUri)
                        scheduler.scheduleNext(entity.id, med.schedule, prev)
                        continue
                    }
                    // Older than the ring window but inside catch-up: account for the
                    // slot honestly as a skipped (missed) dose rather than dropping it.
                    // ux41 issue 1: the guard lives HERE instead of in the outer `if` so
                    // the decision seam sees the real logged value; a slot that already
                    // owns a log row is settled and gets no row written for it either.
                    if (!logged) {
                        dao.insertLog(
                            DoseLogEntity(
                                medId = entity.id,
                                medName = entity.name,
                                scheduledAt = slot,
                                actionAt = nowMillis,
                                action = DoseAction.SKIPPED.name,
                                prn = false,
                            ),
                        )
                    }
                }
            }
            scheduler.scheduleNext(entity.id, med.schedule, now)
        }
    }
}
