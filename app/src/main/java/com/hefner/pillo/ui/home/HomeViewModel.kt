package com.hefner.pillo.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hefner.pillo.PilloApp
import com.hefner.pillo.domain.Adherence
import com.hefner.pillo.domain.DayAdherence
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.Medication
import com.hefner.pillo.domain.StockLogic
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

enum class DoseUiStatus { UPCOMING, DUE, MISSED, TAKEN, LATE, SKIPPED }

data class DoseItem(
    val med: Medication,
    val slotMillis: Long,
    val status: DoseUiStatus,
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
    /** ux33 F1: count of yesterday's unlogged (missed) slots, for the banner. */
    val missedYesterday: Int = 0,
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val container = requireNotNull(PilloApp.get()).container

    private val tick = kotlinx.coroutines.flow.MutableStateFlow(0)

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
            build(meds, logs, settings.clock24h).copy(
                welcomeDismissed = settings.welcomeDismissed,
                batteryOptDismissed = settings.batteryOptDismissed,
            )
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    private fun build(
        meds: List<Medication>,
        logs: List<com.hefner.pillo.domain.DoseLog>,
        clock24h: Boolean,
    ): HomeState {
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        val today = now.toLocalDate()
        val nowMillis = now.toInstant().toEpochMilli()

        val items = mutableListOf<DoseItem>()
        val hasUpcomingToday = meds.any { med ->
            med.active && med.schedule.type != com.hefner.pillo.domain.ScheduleType.PRN &&
                med.schedule.occurrencesOn(today).any { it.atZone(zone).toInstant().toEpochMilli() > nowMillis }
        }
        for (med in meds) {
            if (!med.active) continue
            if (med.schedule.type == com.hefner.pillo.domain.ScheduleType.PRN) continue
            for (slot in med.schedule.occurrencesOn(today)) {
                val slotMillis = slot.atZone(zone).toInstant().toEpochMilli()
                val log = logs.firstOrNull { it.medId == med.id && it.scheduledAt == slotMillis }
                if (slotMillis > nowMillis) {
                    items += DoseItem(med, slotMillis, statusFor(slotMillis, log, now))
                } else if (log != null) {
                    items += DoseItem(med, slotMillis, statusFor(slotMillis, log, now))
                } else {
                    // Unlogged past slot today: keep visible all day as MISSED.
                    items += DoseItem(med, slotMillis, DoseUiStatus.MISSED)
                }
            }
        }
        items.sortBy { it.slotMillis }

        val groups = items
            .groupBy { bucketOf(Instant.ofEpochMilli(it.slotMillis).atZone(zone).toLocalTime()) }
            .map { (bucket, list) -> DoseGroup(bucket, list) }
            .sortedBy { g -> g.items.minOf { it.slotMillis } }

        val next = meds.asSequence()
            .map { it.schedule.nextOccurrenceAfter(now) }
            .filterNotNull()
            .minOrNull()
        // ux31 F3: armed label now reads "Due in 45m · 2:15 PM" (countdown prefix +
        // clock time). Recomputed on every 30s tick, so it genuinely ticks down.
        val nextLabel = next?.let {
            val mins = Duration.between(now, it).toMinutes()
            val due = when {
                mins < 1 -> "Due now"
                mins < 60 -> "Due in ${mins}m"
                else -> "Due in ${mins / 60}h ${mins % 60}m"
            }
            "$due · ${com.hefner.pillo.ui.util.TimeFmt.format(it.toLocalTime(), clock24h)}"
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
            refillMeds = meds.filter { StockLogic.needsRefill(it.stockTrackingEnabled, it.stockCount, it.refillThreshold) },
            prnMeds = meds.filter { it.schedule.type == com.hefner.pillo.domain.ScheduleType.PRN },
            streak = Adherence.currentStreak(days),
            percent = Adherence.percent(days),
            clock24h = clock24h,
            hasUpcomingToday = hasUpcomingToday,
            missedYesterday = missedYesterday,
        )
    }

    private fun statusFor(slotMillis: Long, log: com.hefner.pillo.domain.DoseLog?, now: ZonedDateTime): DoseUiStatus {
        if (log != null) {
            return when (log.action) {
                DoseAction.SKIPPED -> DoseUiStatus.SKIPPED
                DoseAction.EXPIRED -> DoseUiStatus.SKIPPED
                DoseAction.TAKEN ->
                    if (log.actionAt > slotMillis + 60 * 60_000L) DoseUiStatus.LATE else DoseUiStatus.TAKEN
                DoseAction.SNOOZED -> DoseUiStatus.DUE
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
            val reverted = container.repository.undoDose(medId, slotMillis)
            _snack.emit(Snack(if (reverted) "Entry reverted" else "Nothing to undo"))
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

    /** ux31 F1b: persist dismissal of the battery-optimization warning banner. */
    fun dismissBatteryOpt() {
        viewModelScope.launch { container.settings.setBatteryOptDismissed(true) }
    }
}
