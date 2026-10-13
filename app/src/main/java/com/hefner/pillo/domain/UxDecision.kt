package com.hefner.pillo.domain

import java.time.Instant
import java.time.ZoneId

/**
 * The loop's "read-pinned" claims, turned into functions (ux40).
 *
 * ux39's ledger put facts under 'NOT TESTED, stated': the poster's 'later' ladder
 * drifted against the epoch it armed, the `planned_<medId>` record could outlive the
 * decision it recorded, the reboot/catch-up thresholds were literals read by nothing,
 * and the day-marker rule checked a slot's date but never the window it straddles. All
 * four live in the Android layer, where the JVM suite has no legitimate stand-in.
 *
 * This file changes what the app has to read, not what it promises: every function here
 * is the single source the corresponding Activity/scheduler/widget call reads, so the
 * numbers the runtime uses are the numbers the suite asserts — no `AlarmManager` stub
 * that proves the stub, which is exactly what ux39 said it would not build.
 */
object UxDecision {

    /** How often the poster's own 30s handler recomposes (AlarmActivity's TICK_EVERY_MILLIS). */
    const val TICK_EVERY_MILLIS: Long = 30_000L

    /**
     * The one decision a 'later' chip makes, produced ONCE from one `now`: `label` is
     * what the chip prints and `at` is the epoch the tap arms (ux40 issue 0 (1)). Before
     * this moved out of the composition, the poster recomputed `at` off
     * `System.currentTimeMillis()` on every recomposition, so the value the chip
     * promised drifted one tick per tick away from the value it armed.
     */
    data class PlanChip(val minutes: Int, val at: Long, val label: String) {
        /** Is this the choice already on record? See [planSelection]. */
        fun isSelectedAgainst(armedAt: Long): Boolean = planSelection(armedAt, this)
    }

    /**
     * Build the poster's ladder from one clock reading. The vocabulary is unchanged:
     * default-first, distinct, sorted — the same `(listOf(snoozeDefault) +
     * SettingsStore.SNOOZE_OPTIONS)` the composable already reads.
     */
    fun planLadder(minutes: List<Int>, snoozeDefault: Int, nowMillis: Long): List<PlanChip> =
        (listOf(snoozeDefault) + minutes)
            .distinct()
            .sorted()
            .map { PlanChip(minutes = it, at = nowMillis + it * 60_000L, label = "$it min") }

    /**
     * One tick plus a second of rounding slack. The tolerance is now WIDER than the
     * drift it must survive, and that is the point: the old test used one tick against a
     * control that drifted one tick per tick, so a plan armed at t=0 read as UNSELECTED
     * at t=40s and the re-tap silently armed a new time instead of clearing (ux40 issue
     * 0 (3)). Never let a chip that reads as lit be a clear button the user did not ask
     * for — the drift is documented rather than guessed.
     */
    const val PLAN_SELECT_TOLERANCE_MILLIS: Long = TICK_EVERY_MILLIS + 1_000L

    /**
     * Is this chip already the user's choice? Compared against the chip's OWN frozen
     * `at` (the ladder is built once per ticker pass), so no amount of elapsed time can
     * flip a lit chip back to unlit.
     */
    fun planSelection(armedAt: Long, chip: PlanChip): Boolean =
        armedAt > 0L && kotlin.math.abs(armedAt - chip.at) <= PLAN_SELECT_TOLERANCE_MILLIS

    /**
     * What a tap on a LIT chip means (ux40 issue 0 (2)): it clears, and the clear is a
     * decision. 0 is the clear signal the Activity and the scheduler both recognise.
     */
    const val CLEAR_PLAN_SIGNAL_MILLIS: Long = 0L

    /**
     * The (slot) pairs the window straddles — the enumeration `unresolvedSlotsToday()`
     * performs, stated as data: `[slot - window, slot]`, inclusive of the ringing slot.
     */
    fun windowPairs(slotMillis: Long, windowMillis: Long, occurrences: List<Long>): List<Long> =
        occurrences.filter { it >= slotMillis - windowMillis && it <= slotMillis }.sorted()

    /**
     * Does this window need a day named? Not because the slot's date is foreign, but
     * because the window straddles its own date: the two endpoints land on different
     * days, so the rows under the callout genuinely belong to two dates (ux40 issue 4
     * (2), extending PlanDayHandoffTest's rule from "the slot is not today" to "the
     * window crosses today").
     */
    fun windowCrossesDay(slotMillis: Long, windowMillis: Long, zone: ZoneId): Boolean =
        Instant.ofEpochMilli(slotMillis - windowMillis).atZone(zone).toLocalDate() !=
            Instant.ofEpochMilli(slotMillis).atZone(zone).toLocalDate()

    /**
     * The reboot/catch-up decision (ux40 issue 6 (1)). The runtime's two window
     * literals become these constants, so the three documented cases — 5 min overdue
     * rings, 60 min overdue writes exactly one row, 5 h overdue writes nothing — are
     * assertions rather than comments.
     *
     * `logged` is the one input that outranks everything: a slot that already owns a log
     * row is settled, whatever the clock says.
     *
     * NOTE deliberately absent from the decision: the runtime also requires
     * `overdueFor > 25 min` before treating a slot as missed at all (Repository). That
     * is not an honesty threshold — it is a guard against clock skew claiming a dose
     * missed before it is even late. It is documented, not asserted as a moral rule.
     */
    enum class BootAction { RING, MISSED_ROW, NOTHING }

    const val RING_WINDOW_MILLIS: Long = 45 * 60_000L
    const val CATCH_UP_WINDOW_MILLIS: Long = 4 * 60 * 60 * 1_000L
    /** The runtime's skew guard (not part of the decision; see BootAction's note). */
    const val MISSED_GUARD_MILLIS: Long = 25 * 60_000L

    fun bootDecision(
        slotMillis: Long,
        nowMillis: Long,
        ringWindow: Long = RING_WINDOW_MILLIS,
        catchUpWindow: Long = CATCH_UP_WINDOW_MILLIS,
        logged: Boolean,
    ): BootAction {
        if (logged) return BootAction.NOTHING
        val overdueFor = nowMillis - slotMillis
        if (overdueFor <= 0L) return BootAction.NOTHING
        if (overdueFor <= ringWindow) return BootAction.RING
        if (overdueFor <= catchUpWindow) return BootAction.MISSED_ROW
        return BootAction.NOTHING
    }

    /**
     * The plan record as a claim, not a residue (ux40 issue 2 / issue 6 (3)).
     *
     * `planned_<medId>` is written when the user plans and — until ux40 — removed only
     * by `cancel`. The rule the widget needs: a med that owns a TERMINAL decision row at
     * or after its planned slot has decided the dose, so the plan contributes nothing to
     * "next dose": no alarm behind the claim would ever fire. A SNOOZED or EXPIRED row
     * is a reminder, not a decision, so it does not silence the plan.
     */
    data class PlannedEntry(val medId: Long, val atMillis: Long)

    /** Kinds that settle a dose: TAKEN / SKIPPED. Both write a decision row. */
    val TERMINAL_ACTIONS: Set<DoseAction> = setOf(DoseAction.TAKEN, DoseAction.SKIPPED)

    /** Terminal decision rows a med owns (distinct, sorted). */
    fun terminalSlotsFor(logs: List<DoseLog>, medId: Long): List<Long> = logs
        .filter { it.medId == medId && it.action in TERMINAL_ACTIONS && !it.prn }
        .map { it.scheduledAt }
        .distinct()
        .sorted()

    /** Does the plan still stand? False once the med has decided at/after the planned moment. */
    fun planClaimed(plannedAt: Long, terminalSlotsForMed: List<Long>): Boolean =
        plannedAt > 0L && terminalSlotsForMed.none { it >= plannedAt }

    /**
     * The widget's planned candidates, as a pure function of prefs pairs + the log
     * table (ux40 issue 2 (3)). `NextDoseCalc` resolves this shape; this is the shape.
     */
    fun livePlans(
        plannedPairs: List<Pair<Long, Long>>,
        logs: List<DoseLog>,
        activeMedIds: Set<Long>,
        nowMillis: Long,
    ): List<PlannedEntry> = plannedPairs
        .filter { (id, at) -> id in activeMedIds && at > nowMillis }
        .filter { (id, at) -> planClaimed(at, terminalSlotsFor(logs, id)) }
        .map { (id, at) -> PlannedEntry(id, at) }
        .sortedBy { it.atMillis }
}
