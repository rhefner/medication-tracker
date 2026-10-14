package com.hefner.pillo.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hefner.pillo.PilloApp
import com.hefner.pillo.data.Repository
import com.hefner.pillo.domain.Adherence
import com.hefner.pillo.domain.DayAdherence
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.UxDecision
import com.hefner.pillo.domain.Medication
import com.hefner.pillo.domain.StockLogic
import com.hefner.pillo.ui.components.PastDoseOption
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * ux39 issue 2 (5) (vs play-07): ux38 mapped a SNOOZED log straight onto DUE, so Home
 * never had the word at all and a pending dose was relabelled by an entry that meant
 * something else. play-07's row states the fact in its one meta line, so the rung
 * exists here and `statusFor` says it instead of laundering it.
 */
enum class DoseUiStatus {
    /**
     * ux44 issue 2 (usability, sev5): EXPIRED is the alarm's 30-minute cap, written by
     * AlarmActivity when nobody answered the dose. It is a reminder event, not the
     * user's Skip decision, so it gets its own name instead of borrowing SKIPPED's.
     */
    UPCOMING, DUE, MISSED, TAKEN, LATE, SKIPPED, SNOOZED, EXPIRED,
}

data class DoseItem(
    val med: Medication,
    val slotMillis: Long,
    val status: DoseUiStatus,
    /**
     * ux38 issue 3 (1): the log behind this slot was written out of band (History's
     * back-fill), so its `actionAt` is hours away from `slotMillis`. Home used to
     * credit it as the slot itself — the ring counted a 19:30 entry as an 8:00 dose.
     * Carrying the flag lets the row/ring say BACK-DATED / LATE instead, which is the
     * same fact History's detail sheet already states.
     */
    val backfilled: Boolean = false,
)

data class DoseGroup(val label: String, val items: List<DoseItem>)

data class HomeState(
    val loading: Boolean = true,
    val groups: List<DoseGroup> = emptyList(),
    val nextLabel: String? = null,
    val refillMeds: List<Medication> = emptyList(),
    val prnMeds: List<Medication> = emptyList(),
    val streak: Int = 0,
    val percent: Int = 100,
    val clock24h: Boolean = false,
    /** True when there are future slots today (list is not "empty", just later). */
    val hasUpcomingToday: Boolean = false,
    /** True once the user dismissed the first-run welcome card. */
    val welcomeDismissed: Boolean = false,
    /** ux31 F1b: True once the user dismissed the battery-optimization warning banner. */
    val batteryOptDismissed: Boolean = false,
    /**
     * ux44 issue 3 (usability, ranked #1 / sev 8.0): the live alarm-health fact behind
     * Home's ONE attention card. Carried in state so the card's guard is the same value
     * the ViewModel asserted, not a second system read inside the composable.
     */
    val alarmBlocked: Boolean = false,
    /** ux44 issue 3: the alarm card is dismissed for today. */
    val alarmBlockedDismissedToday: Boolean = false,
    /** ux44 issue 3: the "not logged from yesterday" card is dismissed for today. */
    val missedDismissedToday: Boolean = false,
    /** ux33 F1: count of yesterday's unlogged (missed) slots, for the banner. */
    val missedYesterday: Int = 0,
    /**
     * ux38 issue 3 (2): today's slots with no log row, when there is at least one
     * active scheduled med to attribute them to. That is exactly the population
     * History's back-fill is for, and Home used to answer "All caught up" about it
     * without ever offering the honest entry.
     */
    val unloggedToday: Int = 0,
    /** ux37 issue 6 (hoisted ux38): active meds the back-fill sheet can attribute to. */
    val pastDoseMedOptions: List<PastDoseOption> = emptyList(),
    /**
     * ux38 issue 2 (c): the alarm's "View N medications" hands Home a slot set. Those
     * slots render normally, and the flag says WHY they are called out — so arriving
     * from a poster that counted a window is visibly different from opening the app.
     */
    val highlightedSlots: Set<Long> = emptySet(),
    /** ux38 issue 2 (c): the meds behind the poster's window, so Home can name them. */
    val highlightedMedNames: List<String> = emptyList(),
    /**
     * ux39 issue 1 (3): the day the poster's window belongs to, ONLY when that is not
     * today. An intent extra that nothing reads is an argument the app advertises and
     * ignores; carrying it here makes the landing callout say the one thing the poster
     * otherwise leaves ambiguous, which is the whole reason the extra exists.
     */
    val highlightedDayLabel: String? = null,
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val container = requireNotNull(PilloApp.get()).container

    /**
     * ux44 issue 3: the two per-day dismissal keys — one per condition, one card. A
     * companion rather than a property so `dismissPrefs` initialization order is not
     * observable from the call sites.
     */
    private companion object {
        const val KEY_ALARM_DISMISS = "alarm_blocked"
        const val KEY_MISSED_DISMISS = "missed_yesterday"
    }

    private val tick = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** ux38 issue 2 (c): the slots the alarm's poster sent the user to read. */
    private val planSlots = kotlinx.coroutines.flow.MutableStateFlow<Set<Long>>(emptySet())
    private val planMeds = kotlinx.coroutines.flow.MutableStateFlow<List<Long>>(emptyList())

    /** ux39 issue 1 (3): the day the handoff carries, resolved once at delivery. */
    private val planDay = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** ux39 issue 1 (3): only a non-today day needs a label. */
    private fun dayLabel(raw: String?): String? = raw?.let { iso ->
        runCatching {
            val d = java.time.LocalDate.parse(iso)
            if (d == java.time.LocalDate.now()) null
            else d.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))
        }.getOrNull()
    }

    /** Called when the alarm poster launched the app on its window. */
    fun showPlanWindow(slots: List<Long>, meds: List<Long> = emptyList(), day: String? = null) {
        planSlots.value = slots.toSet()
        planMeds.value = meds.distinct()
        planDay.value = dayLabel(day)
    }

    /**
     * Clears the callout once the user navigates away / dismisses.
     *
     * ux39 issue 1 (2): this used to reset planSlots only, so the next `stateIn`
     * emission repopulated `highlightedMedNames` from the untouched planMeds and the
     * callout re-lit itself — 'Done' could not close what it advertised. Both halves of
     * the handoff clear together, so "Done" means done and the promise that the first
     * interaction anywhere clears it is true for both fields, not one.
     */
    fun clearPlanWindow() {
        planSlots.value = emptySet()
        planMeds.value = emptyList()
        planDay.value = null
    }

    /**
     * ux39 issue 1 (2) (vs play-02): "first interaction anywhere clears it" was a
     * comment with no writer behind it — `clearPlanWindow` was reached only by the
     * card's own two taps, so navigating Home -> Meds -> Home left a stale mailbox that
     * per-Activity-instance state could not. Leaving the Home route clears it, which is
     * the interaction the sentence always described.
     */
    fun onHomeLeft() = clearPlanWindow()

    init {
        viewModelScope.launch {
            while (true) {
                delay(30_000)
                tick.value += 1
            }
        }
    }

    val state: StateFlow<HomeState> =
        combine(
            container.repository.observeActiveMeds(),
            // Full log set for slot-status lookups; the adherence percent window is still
            // 30 days (Adherence.windowDays default), which matches Pillo's 30-day metric.
            container.repository.observeLogsSince(0L),
            container.settings.flow,
            tick,
        ) { meds, logs, settings, _ ->
            // ux44 issue 5: one instant per derived state. `now` is snapped to the
            // minute start so a re-emission inside the SAME minute re-derives a
            // byte-identical countdown; only a real minute change can alter it.
            val now = ZonedDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MINUTES)
            build(meds, logs, settings.clock24h, now).copy(
                welcomeDismissed = settings.welcomeDismissed,
                batteryOptDismissed = settings.batteryOptDismissed,
                highlightedSlots = planSlots.value,
                highlightedMedNames = planMeds.value.mapNotNull { id ->
                    runCatching { container.repository.getMed(id)?.name }.getOrNull()
                }.distinct(),
                highlightedDayLabel = planDay.value,
            )
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    /**
     * ux44 issue 5 (usability, sev3): [now] is an ARGUMENT, not a clock read. `build`
     * ran on every emission (a settings write, a log write, the 30s tick), and each of
     * those reads `now` a few milliseconds apart — which is precisely how one 8:00 PM
     * slot rendered as 2h 46m and then 2h 43m. One instant per derived state, taken by
     * the stream that owns the emission, is what makes the countdown stable.
     */
    private fun build(
        meds: List<Medication>,
        logs: List<com.hefner.pillo.domain.DoseLog>,
        clock24h: Boolean,
        now: ZonedDateTime,
    ): HomeState {
        val zone = now.zone
        // ux44 issue 3: live alarm health, read per derivation — never `remember`ed in
        // the composable, where it could neither re-check a grant the user made after
        // the first composition nor be asserted anywhere but on-device.
        val alarmBlockedNow = alarmBlockedByBattery()
        // ux44 issue 1: the ONE source for Home's "Next alarm" — the live armed instant
        // the scheduler holds, so the claim dies the moment the alarm does. The
        // derivation itself is [nextAlarmSlotOf]: pure, so the rule is unit-testable.
        val nextAlarmSlot = nextAlarmSlotOf(armedNextFireMillis(), now)
        val today = now.toLocalDate()
        val nowMillis = now.toInstant().toEpochMilli()

        val items = mutableListOf<DoseItem>()
        val hasUpcomingToday = meds.any { med ->
            med.active && med.schedule.type != com.hefner.pillo.domain.ScheduleType.PRN &&
                med.schedule.occurrencesOn(today).any { it.atZone(zone).toInstant().toEpochMilli() > nowMillis }
        }
        var unloggedToday = 0
        for (med in meds) {
            if (!med.active) continue
            if (med.schedule.type == com.hefner.pillo.domain.ScheduleType.PRN) continue
            for (slot in med.schedule.occurrencesOn(today)) {
                val slotMillis = slot.atZone(zone).toInstant().toEpochMilli()
                val log = logs.firstOrNull { it.medId == med.id && it.scheduledAt == slotMillis }
                if (slotMillis > nowMillis) {
                    items += DoseItem(med, slotMillis, statusFor(slotMillis, log, now))
                } else if (log != null) {
                    // ux38 issue 3: `statusFor` keys on actionAt already, so a
                    // back-dated TAKEN row already reads LATE here; carrying
                    // log.manual makes the row say WHY it is late instead of leaving
                    // the day's arithmetic to be explained only in History.
                    // ux46: a SAME-DAY late take badges Late, not Back-dated — the
                    // cross-day memory is the only out-of-band kind.
                    val backfilled = log.manual && !UxDecision.isSameDayLate(slotMillis, log.actionAt, zone)
                    items += DoseItem(med, slotMillis, statusFor(slotMillis, log, now), backfilled)
                } else {
                    // Unlogged past slot today: keep visible all day as MISSED.
                    items += DoseItem(med, slotMillis, DoseUiStatus.MISSED)
                    if (slotMillis <= nowMillis) unloggedToday++
                }
            }
        }
        // An unlogged slot whose med has no other reason to be here is exactly what
        // History's back-fill exists for, so Home's empty branch can name it honestly.
        val hasScheduledMeds = meds.any {
            it.active && it.schedule.type != com.hefner.pillo.domain.ScheduleType.PRN && it.schedule.isActive()
        }
        items.sortBy { it.slotMillis }

        val groups = items
            .groupBy { bucketOf(Instant.ofEpochMilli(it.slotMillis).atZone(zone).toLocalTime()) }
            .map { (bucket, list) -> DoseGroup(bucket, list) }
            .sortedBy { g -> g.items.minOf { it.slotMillis } }

        // ux44 issue 1 (usability, sev5) + issue 5 (usability, sev3): the readout was
        // derived by re-walking every schedule against `now` INSIDE build(), which is
        // called on every emission (DB write, settings change, tick). That had two
        // symptoms the harness caught: (a) Home claimed "Due in 2h 46m · 8:00 PM" from a
        // schedule that no alarm was armed for — the claim came from the schedule, not
        // from the OS — and (b) the same slot rendered as 2h 46m, then 2h 43m, because
        // `now` moved inside the derivation. Both go away by sourcing the instant from
        // the SCHEDULER (the one thing that knows whether an alarm is live) and by
        // deriving the label from whole minutes at a tick boundary.
        val nextSlot = nextAlarmSlot
        val nextLabel = nextSlot?.let { slot ->
            DueCountdown.lines(slot, now, clock24h).let { (head, countdown) ->
                if (countdown == null) head else "$countdown · $head"
            }
        }

        val days: List<DayAdherence> = Adherence.windowDays(meds, logs, today, zone)
        // ux33 F1: yesterday's unlogged slots stay "missed" even after midnight —
        // they never reach History (no log row) and silently drag the 30-day
        // adherence down. Count them so Home can surface a "Missed yesterday"
        // banner instead of an unexplained dip.
        val yesterday = today.minusDays(1)
        var missedYesterday = 0
        for (med in meds) {
            if (!med.active) continue
            if (med.schedule.type == com.hefner.pillo.domain.ScheduleType.PRN) continue
            for (slot in med.schedule.occurrencesOn(yesterday)) {
                val slotMillis = slot.atZone(zone).toInstant().toEpochMilli()
                val logged = logs.any { it.medId == med.id && it.scheduledAt == slotMillis }
                if (!logged) missedYesterday++
            }
        }
        return HomeState(
            loading = false,
            groups = groups,
            nextLabel = nextLabel,
            // ux44 issue 3: the guard facts, read at derivation time so a grant that
            // happened after the last composition still changes the answer immediately.
            alarmBlocked = alarmBlockedNow,
            alarmBlockedDismissedToday = dismissedToday(KEY_ALARM_DISMISS),
            missedDismissedToday = dismissedToday(KEY_MISSED_DISMISS),
            refillMeds = meds.filter { StockLogic.needsRefill(it.stockTrackingEnabled, it.stockCount, it.refillThreshold) },
            prnMeds = meds.filter { it.schedule.type == com.hefner.pillo.domain.ScheduleType.PRN },
            streak = Adherence.currentStreak(days),
            percent = Adherence.percent(days),
            clock24h = clock24h,
            hasUpcomingToday = hasUpcomingToday,
            missedYesterday = missedYesterday,
            unloggedToday = if (hasScheduledMeds) unloggedToday else 0,
            pastDoseMedOptions = meds.filter { it.active }
                .map {
                    PastDoseOption(
                        id = it.id,
                        name = it.name,
                        amount = it.amount,
                        stockCount = it.stockCount,
                        tracked = it.stockTrackingEnabled,
                    )
                }
                .sortedBy { it.name },
        )
    }

    /**
     * ux39 issue 3 (2): the SKIPPED rows a Skip-all leaves in the window, as a pure
     * count. The ringing slot is deliberately NOT among them — play-02's "no more
     * reminders" is proven by the ringing med's alarm (cancelRinging), and the window's
     * own rows are what a recompute could re-derive. Keep this a function of (meds,
     * logs, window, now) and the invariant is testable without Android.
     */
    fun skippedRowsInWindow(
        meds: List<Medication>,
        logs: List<com.hefner.pillo.domain.DoseLog>,
        window: List<Pair<Long, Long>>,
        now: ZonedDateTime,
    ): Int {
        var skipped = 0
        val ringingSlot = window.maxOfOrNull { it.second }
        for ((id, millis) in window) {
            val logged = logs.any { it.medId == id && it.scheduledAt == millis }
            if (logged) continue
            val med = meds.firstOrNull { it.id == id } ?: continue
            if (med.schedule.type == com.hefner.pillo.domain.ScheduleType.PRN) continue
            if (millis == ringingSlot) continue
            if (med.schedule.previousOccurrence(now) == null) continue
            skipped++
        }
        return skipped
    }

    /**
     * ux44 issue 1 (usability, sev5): Home's "Next alarm" is a claim about a LIVE
     * alarm, so it is derived from the armed instant the scheduler holds, not from a
     * schedule walk that ignores whether the OS was ever given one. Pure and testable:
     * a stale instant (already past) returns null, which renders "None scheduled" — the
     * honest empty state the harness never got to see.
     */
    fun nextAlarmSlotOf(armedNextMillis: Long?, now: ZonedDateTime): Long? =
        armedNextMillis?.takeIf { it > now.toInstant().toEpochMilli() }

    /**
     * ux44 issue 1: the live armed instant, delegated to the scheduler's persisted
     * record so it survives a process restart. Wrapped so a missing container can never
     * fail a Home render.
     */
    private fun armedNextFireMillis(): Long? =
        runCatching { container.scheduler.armedNextFireMillis() }.getOrNull()

    /** ux44 issue 3: the app-wide battery/doze verdict behind Home's attention card. */
    private fun alarmBlockedByBattery(): Boolean =
        runCatching { (getApplication<PilloApp>()).container.alarmBlockedByBattery }.getOrDefault(false)

    /**
     * ux44 issue 3 (usability, ranked #1 / sev 8.0): dismissal was a permanent boolean
     * — which is why "Alarms may be blocked" could reappear after the user granted the
     * exemption (its guard re-read the system on every composition and never trusted the
     * flag) while "Missed yesterday" could be silenced forever. Dismissal is now PER
     * DAY: the card stops interrupting today and returns tomorrow if the condition is
     * still true. The condition itself is re-read at derivation time, not snapshotted.
     */
    private val dismissPrefs = getApplication<Application>()
        .getSharedPreferences("pillo_home_dismissals", android.content.Context.MODE_PRIVATE)

    private fun dismissedToday(key: String): Boolean =
        dismissPrefs.getString(key + "_day", null) == LocalDate.now().toString()

    /** Records today's dismissal for [key]; a new day makes the card eligible again. */
    private fun dismissToday(key: String) {
        dismissPrefs.edit().putString(key + "_day", LocalDate.now().toString()).apply()
    }

    private fun statusFor(slotMillis: Long, log: com.hefner.pillo.domain.DoseLog?, now: ZonedDateTime): DoseUiStatus {
        if (log != null) {
            return when (log.action) {
                DoseAction.SKIPPED -> DoseUiStatus.SKIPPED
                // ux44 issue 2 (usability, sev5) — the honest DoseLog semantics are
                // PRESERVED, and one more of them becomes visible: EXPIRED is the
                // alarm's own 30-minute cap, written when nobody answered. It is not
                // the user's Skip decision, and folding it into "Skipped" let a ring
                // the user never touched read as a deliberate no. The row says EXPIRED.
                DoseAction.EXPIRED -> DoseUiStatus.EXPIRED
                DoseAction.TAKEN ->
                    if (log.actionAt > slotMillis + 60 * 60_000L) DoseUiStatus.LATE else DoseUiStatus.TAKEN
                // ux39 issue 2 (5): SNOOZED reads SNOOZED. The slot is still pending —
                // that is what the pending branch of DoseActionsBlock does — but the
                // chip states the reason instead of hiding it under DUE.
                DoseAction.SNOOZED -> DoseUiStatus.SNOOZED
            }
        }
        return if (slotMillis <= now.toInstant().toEpochMilli()) DoseUiStatus.DUE else DoseUiStatus.UPCOMING
    }

    private fun bucketOf(time: LocalTime): String = when {
        time in LocalTime.of(5, 0)..LocalTime.of(11, 59) -> "Morning"
        time in LocalTime.of(12, 0)..LocalTime.of(16, 59) -> "Afternoon"
        time in LocalTime.of(17, 0)..LocalTime.of(20, 59) -> "Evening"
        else -> "Night"
    }

    /** Observable event stream for snackbar feedback. */
    data class Snack(val message: String, val undoMedId: Long = -1, val undoSlot: Long = -1)

    private val _snack = kotlinx.coroutines.flow.MutableSharedFlow<Snack>(extraBufferCapacity = 8)
    val snack: kotlinx.coroutines.flow.SharedFlow<Snack> = _snack

    /**
     * ux40 issue 1 (1) (vs play-06/07): Home's Take/Skip/Undo wrote a log and the only
     * text result lived in the Snackbar — a separate focus path. `onClickLabel` puts the
     * same claim on the control itself. This is the string set that resolves there: one
     * owner for the wording, no second vocabulary that can drift from the snackbar.
     */
    fun rowResultText(med: Medication, action: DoseAction, written: Boolean, stockAfter: Int?): String {
        if (!written) return "Already logged"
        val stock = stockAfter?.let { " - $it left" } ?: ""
        return when (action) {
            DoseAction.TAKEN -> "${med.name} taken$stock"
            DoseAction.SKIPPED -> "Skipped - won't remind again"
            else -> "${med.name} logged"
        }
    }

    /** Same idea for Undo: what a reverted entry costs the user is the sentence. */
    fun undoResultText(reverted: Boolean): String =
        if (reverted) "Entry reverted" else "Nothing to undo"

    fun take(med: Medication, slotMillis: Long) {
        viewModelScope.launch {
            val (written, stockAfter) = container.repository.logDose(med, slotMillis, DoseAction.TAKEN)
            // ux33 F8: the decrement was invisible — report the remaining stock
            // honestly in the snackbar ("Taken - 11 left").
            val stockSuffix = stockAfter?.let { " - $it left" } ?: ""
            _snack.emit(
                if (written) Snack("${med.name} taken$stockSuffix", med.id, slotMillis) else Snack("Already logged"),
            )
        }
    }

    fun skip(med: Medication, slotMillis: Long) {
        viewModelScope.launch {
            // ux33 F4: a skip permanently logs SKIPPED and stops reminders for
            // that slot - the snackbar must say so instead of a bare "skipped".
            // ux33 F8: logDose returns (written, stockAfter); skip has no stock
            // relevance but must consume the pair.
            val (written, _) = container.repository.logDose(med, slotMillis, DoseAction.SKIPPED)
            _snack.emit(
                if (written) Snack("Skipped - won't remind again", med.id, slotMillis) else Snack("Already logged"),
            )
        }
    }

    fun undo(medId: Long, slotMillis: Long) {
        viewModelScope.launch {
            // ux42 issue 1 (vs play-04): the write's outcome owns the sentence,
            // including whether the row's stock effect is reversible. Same text the
            // other two surfaces emit — one vocabulary for one undo.
            val outcome = container.repository.undoDose(medId, slotMillis)
            _snack.emit(Snack(Repository.undoOutcomeText(outcome)))
        }
    }

    fun takePrn(med: Medication) {
        viewModelScope.launch {
            val (written, _) = container.repository.logDose(med, 0L, DoseAction.TAKEN, prn = true)
            _snack.emit(if (written) Snack("${med.name} logged") else Snack("Already logged"))
        }
    }

    fun dismissWelcome() {
        viewModelScope.launch { container.settings.setWelcomeDismissed(true) }
    }

    /**
     * ux38 issue 3 (2): Home's back-fill entry. Same write path History owns —
     * `Repository.logManualPastDose`, no re-anchor, no streak credit — so there is
     * one honest past entry, reachable from two surfaces. (3) routes it here rather
     * than duplicating the sheet's write.
     */
    fun logPastDose(medId: Long, day: java.time.LocalDate, time: java.time.LocalTime) {
        viewModelScope.launch {
            val slotMillis = java.time.ZonedDateTime.of(day, time, java.time.ZoneId.systemDefault())
                .toInstant().toEpochMilli()
            val (written, stockAfter) =
                container.repository.logManualPastDose(medId, slotMillis, System.currentTimeMillis())
            if (!written) {
                _snack.emit(Snack("Already logged for that slot"))
                return@launch
            }
            // ux38 issue 3 (5): name the DOSE, not the bottle. The review's finding
            // was that the toast reported `stockAfter` (an effect on supply) instead
            // of what the write actually changed. Stock is the suffix when tracked.
            val med = container.repository.getMed(medId)
            val dayLabel = day.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))
            val stockSuffix = stockAfter?.let { " - $it left" } ?: ""
            _snack.emit(
                Snack("${med?.name ?: "Dose"} logged for $dayLabel$stockSuffix — not counted in the streak"),
            )
        }
    }

    /** ux31 F1b: persist dismissal of the battery-optimization warning banner. */
    fun dismissBatteryOpt() {
        viewModelScope.launch { container.settings.setBatteryOptDismissed(true) }
        // ux44 issue 3 (usability, ranked #1 / sev 8.0): the permanent flag is gone as
        // the guard. A day-scoped record is written alongside it so the old persisted
        // value keeps working (no regression) while the card's guard is the day rule.
        dismissToday(KEY_ALARM_DISMISS)
    }

    /**
     * ux44 issue 3 (usability, ranked #1 / sev 8.0): dismiss the attention card for
     * today. `kind` is [HomeAttention.ALARM_BLOCKED] or [HomeAttention.UNLOGGED_YESTERDAY];
     * an unknown kind is a no-op rather than a silent wrong-key write.
     */
    fun dismissAttention(kind: HomeAttention) {
        when (kind) {
            HomeAttention.ALARM_BLOCKED -> dismissBatteryOpt()
            HomeAttention.UNLOGGED_YESTERDAY -> dismissToday(KEY_MISSED_DISMISS)
            HomeAttention.NONE -> Unit
        }
    }

}
