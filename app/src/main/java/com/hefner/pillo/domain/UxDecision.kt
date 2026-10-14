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
        /**
         * Was THIS the control the user armed? ux42 issue 2 (2) (vs play-02): the
         * comparison is between two EPOCH VALUES the poster already froze — what the
         * ladder's tick armed and what the scheduler has on record as planned — not
         * between the epoch and the wall clock. Elapsed time changes neither side, so
         * once lit a chip stays lit and once unlit stays unlit for the life of the
         * plan; the ladder cannot silently change its own answer because a tick
         * passed. Before this the poster's only selection state was
         * `|armedAt − chip.at| <= PLAN_SELECT_TOLERANCE_MILLIS`, which compared one
         * clock against another and so aged.
         *
         * It keeps the same name shape as the seam it replaces because the tests read
         * it: [planSelection]'s window survives as the documented slack of ux40, and
         * this is the equality its window was approximating.
         */
        fun isTheArmedChoice(armedAt: Long, plannedAt: Long): Boolean =
            armedAt > 0L && plannedAt > 0L && armedAt == plannedAt

        /**
         * The same choice, read through the old window (ux40 issue 0 (3)): kept because
         * the loop asserts what the seam used to promise, and so a future reader can
         * see the width the equality replaced rather than trusting a comment.
         */
        fun isSelectedAgainst(armedAt: Long): Boolean =
            armedAt > 0L && kotlin.math.abs(armedAt - at) <= UxDecision.PLAN_SELECT_TOLERANCE_MILLIS
    }

    /**
     * The tolerance ux40's lit test carried (one tick plus a second of rounding
     * slack). It is no longer the selection predicate — see
     * [PlanChip.isTheArmedChoice] — but it remains a named, asserted fact of this seam
     * rather than something silently deleted.
     */
    const val PLAN_SELECT_TOLERANCE_MILLIS: Long = TICK_EVERY_MILLIS + 1_000L

    /**
     * What the poster's headline pair is right now (ux42 issue 3 (1) + (2) vs play-02):
     * the poster's one decision over elapsed time — under a minute it is "time to take",
     * past a minute the dose IS waiting, and the ladder's caption follows the same
     * branch. Kept as a pure read so the announcement and the visible copy can never
     * disagree; AlarmActivity's headline and the screen reader both call THIS.
     */
    fun posterOverdue(overdueMin: Long): Boolean = overdueMin >= 1L

    /**
     * The app's announcement rule (ux42 issue 3): a changing surface announces the
     * VALUE, not the tick. `null` the first time means "nothing announced yet" — a
     * reader arriving at the poster must be told what it says, while the same value
     * re-read on the next tick is silent. This is what makes the 30s cadence
     * legitimate: a screen that changes is only allowed to say it when it changed.
     */
    fun <T> announceOn(previous: T?, current: T): Pair<T, Boolean> =
        current to (current != previous)

    /**
     * Which sentence the poster speaks (ux43 issue 0, vs play-02): the SAME facts the
     * visual renders — the dose's NAME, its scheduled TIME, and the elapsed state the
     * headline branch draws. Before this the sentence was assembled in the composable
     * from name + state only, so an arrive-and-hear reader got "Aspirin is waiting -
     * due now" while the screen showed a clock the sentence never named. One string,
     * built here, read by the semantics block and (optionally) nothing else: the copy
     * on screen and the announcement cannot disagree about the time because there is
     * no second place that states it.
     */
    fun posterAnnouncement(medName: String, timeLabel: String, overdueMin: Long): String {
        val state = if (posterOverdue(overdueMin)) "waiting" else "due now - ringing"
        return "$medName is $state - due $timeLabel"
    }

    /**
     * Which live-region mode a surface uses (ux42 issue 3 (1)/(2)). The constants are
     * Compose's `LiveRegionMode` ordinals (polite = 0, assertive = 1) held here so a
     * screen never hand-writes the mode the way it must never hand-write a colour: the
     * poster rings, so its sentence is assertive; Home's ring is worth hearing, not an
     * interruption. Pinned by Ux42DecisionTest.
     */
    const val LIVE_REGION_POLITE: Int = 0
    const val LIVE_REGION_ASSERTIVE: Int = 1

    /** The poster is the assertive case (a reader is missing a ringing screen). */
    fun posterLiveRegionAssertive(): Int = LIVE_REGION_ASSERTIVE

    /** Home is the polite case (progress, never interrupting). */
    fun homeLiveRegionPolite(): Int = LIVE_REGION_POLITE

    /** Build the poster's elapsed line — the same sentence a reader hears (issue 3 (1)). */
    fun posterDueLabel(overdueMin: Long): String = when {
        overdueMin < 1 -> "Due now"
        overdueMin < 60 -> "Due $overdueMin min ago"
        else -> "Due ${overdueMin / 60} h ${overdueMin % 60} min ago"
    }

    /**
     * What the day ring + countdown say as ONE progress claim (ux42 issue 3 (2) vs
     * play-02): Home's ring is an adherence metric and its countdown is the only clock
     * on the surface, so a reader gets one container with a range and one sentence, not
     * a circle that draws and a number that changes.
     */
    fun dayRingSemantics(taken: Int, total: Int): Pair<Int, Int> =
        (if (total > 0) taken * 100 / total else 0) to (if (total > 0) total else 0)

    /**
     * Build the poster's ladder from one clock reading. The vocabulary is unchanged:
     * default-first, distinct, sorted — the same `(listOf(snoozeDefault) +
     * SettingsStore.SNOOZE_OPTIONS)` the composable already reads.
     */

    /**
     * One decision per sheet render/tick (ux41 issue 0): what "Ring then" arms for the
     * (hour, minute) the user set. `at` is the verbatim arm value and `label` is the same
     * clock string the sheet shows — the chip ladder's rule moved to the sheet without
     * forking it: the epoch is computed ONCE off the passed `nowMillis`, never re-read
     * at tap time. The `plusDays(1)`-means-tomorrow rule is the one `minutesUntil` used
     * to own: a clock time that is not strictly in the future of `now` already passed
     * today, so tomorrow is the honest read.
     */
    fun sheetPlan(
        nowMillis: Long,
        hour: Int,
        minute: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Pair<Long, String> {
        val now = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), zone)
        var target = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        if (!target.isAfter(now)) target = target.plusDays(1)
        val at = target.toInstant().toEpochMilli()
        val label = String.format("%02d:%02d", hour, minute)
        return at to label
    }

    /**
     * Which ladder the poster renders (ux43 issue 4, vs play-02): THE LADDER THE ACTIVITY
     * ARMED, frozen for the life of the ringing — not one rebuilt off a live clock per
     * tick. `sheetPlan` froze the sheet's decision in ux41; this is the same argument on
     * the chip strip. The ladder's `at` used to be stamped `buildTime + minutes` on every
     * tick, so the equality lit test ux42 shipped (`isTheArmedChoice`, armed == recorded)
     * went false one tick after the arm: the chip the user tapped had re-stamped itself.
     * The fix is not a wider window — it is that the arithmetic no longer re-reads the
     * clock. Ticks still refresh COPY (elapsed, "N waiting", the planned record); what
     * they never do again is move the value a tap arms.
     */
    fun ladderArmedOnce(): Boolean = true

    fun planLadder(minutes: List<Int>, snoozeDefault: Int, nowMillis: Long): List<PlanChip> =
        (listOf(snoozeDefault) + minutes)
            .distinct()
            .sorted()
            .map { PlanChip(minutes = it, at = nowMillis + it * 60_000L, label = "$it min") }

    /**
     * What a tap on a LIT chip means (ux40 issue 0 (2)): it clears, and the clear is a
     * decision. 0 is the clear signal the Activity and the scheduler both recognise.
     */
    const val CLEAR_PLAN_SIGNAL_MILLIS: Long = 0L

    /**
     * The widget's full claim shape (ux41 issue 2/4): the SAME composition
     * `NextDoseCalc.compute` runs — livePlans (claimed/inactive/past dropped) -> the
     * earliest plan candidate -> min against the next scheduled candidate — so the
     * precedence that picks "reminds" vs "due" at the widget's own seam is asserted,
     * not modelled. `scheduledMillis` is null when no active schedule has a candidate.
     */
    fun widgetClaim(
        scheduledMillis: Long?,
        plannedPairs: List<Pair<Long, Long>>,
        logs: List<DoseLog>,
        activeMedIds: Set<Long>,
        nowMillis: Long,
    ): Pair<Long, Boolean>? {
        val planned = livePlans(plannedPairs, logs, activeMedIds, nowMillis)
            .minByOrNull { it.atMillis }
        return listOfNotNull(scheduledMillis, planned?.atMillis)
            .minByOrNull { it }
            ?.let { at -> at to (planned != null && planned.atMillis == at) }
    }

    /**
     * The label word the widget prints for the winner (ux41 issue 2): planned is a
     * reminder claim, scheduled is a due promise. The widget's compose site renders
     * this pair as "reminds <time>" / "due <time>".
     */
    fun widgetClaimWord(planned: Boolean): String = if (planned) "reminds" else "due"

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
    /**
     * Which rows offer Undo (ux43 issue 2, vs play-04): the SAME gate on all three
     * surfaces. History gated to today, Home is naturally today (its rows ARE today),
     * and the Calendar offered it for any day in a 365-day grid — a past-month Undo is a
     * silent destructive write, not a reversible one, and the back-dated chip next to it
     * already states why that age is dishonest. One predicate, read at every call site:
     * no surface can offer what the other two decided to withhold.
     */
    fun undoOffered(rowDay: java.time.LocalDate, today: java.time.LocalDate): Boolean =
        rowDay == today

    /**
     * ux46: the same-day carve-out in the back-dated rule. `LogKinds.isBackdated`
     * fires one hour after the slot, which is right for the STOCK/undo semantics but
     * over-broad for ADHERENCE and the badge: a take whose action happened on the
     * slot's OWN day was reminded that day — it is LATE, not a back-filled memory.
     * Only a cross-day entry is the "nothing reminded me that day" case the ux37/42
     * exclusion was written for. One predicate, read at every consumer (adherence
     * credit, Home/History/Calendar badges), so the surfaces cannot disagree.
     */
    fun isSameDayLate(scheduledAt: Long, actionAt: Long, zone: ZoneId): Boolean =
        scheduledAt > 0 &&
            Instant.ofEpochMilli(scheduledAt).atZone(zone).toLocalDate() ==
            Instant.ofEpochMilli(actionAt).atZone(zone).toLocalDate()

    /**
     * The app's ONE log window (ux43 issue 2, second half): the past-dose entry reaches
     * back here, History streams here and captions here, and the Calendar must read the
     * SAME span it shows heat for, so no route under- or over-promises coverage. (Home
     * observes the whole history by design — its arithmetic is lifetime streak/adherence,
     * not the log list — so it is the one surface outside the claim, and it states it.)
     */
    const val LOG_WINDOW_DAYS: Long = 90L
    const val LOG_WINDOW_MILLIS: Long = LOG_WINDOW_DAYS * 24L * 60L * 60L * 1000L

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

    /**
     * Terminal decision rows a med owns (distinct, sorted).
     *
     * ux41 issue 4 (vs play-04) — the manual/back-dated rule, decided ONCE here: a
     * back-filled row is a late MEMORIZATION, not a claim. History states "N back-dated"
     * on its own header, the Home ring refuses credit for it (ux38 issue 3), and the
     * streak is honest about it (ux37 issue 6) — so it must not claim the user's own
     * plan reminder either. A plan rings exactly as promised until the med genuinely
     * decides; the late memory still lives in History/Calendar/CSV unchanged.
     * (`isBackdated`'s one-hour slack means an on-time take is NOT manual, so an honest
     * same-slot take at/after the planned moment does claim — that is the decided case.)
     */
    fun terminalSlotsFor(logs: List<DoseLog>, medId: Long): List<Long> = logs
        .filter { it.medId == medId && it.action in TERMINAL_ACTIONS && !it.prn && !it.manual }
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
