package com.hefner.pillo.ui.calendar

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hefner.pillo.PilloApp
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.Medication
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

enum class SlotStatus { TAKEN, LATE, SKIPPED, MISSED, UPCOMING }

data class CalSlot(
    val slotMillis: Long,
    val med: Medication,
    val status: SlotStatus,
)

data class CalDay(
    val date: LocalDate,
    val total: Int,
    val taken: Int,
)

data class CalendarState(
    val month: YearMonth,
    /** Day-of-week offset for the 1st (0 = Sunday, Sunday-start weeks). */
    val leadingBlanks: Int,
    /** One entry per day of the month, always present. */
    val days: List<CalDay>,
    val selected: LocalDate?,
    val selectedSlots: List<CalSlot>,
    val clock24h: Boolean,
    val today: LocalDate,
)

class CalendarViewModel(app: Application) : AndroidViewModel(app) {

    private val container = requireNotNull(PilloApp.get()).container

    private val month = MutableStateFlow(YearMonth.now())
    private val selected = MutableStateFlow(LocalDate.now())

    init {
        viewModelScope.launch { container.settings.refresh() }
    }

    val state: StateFlow<CalendarState> = combine(
        container.repository.observeActiveMeds(),
        container.repository.observeLogsSince(System.currentTimeMillis() - 365L * 24 * 3600_000),
        container.settings.flow,
        month,
        selected,
    ) { meds, logs, settings, m, sel ->
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        val today = now.toLocalDate()
        // Key on (medId, slot): two meds sharing a time must not share one log.
        val logsBySlot = logs.filter { it.scheduledAt > 0 }.associateBy { it.medId to it.scheduledAt }

        val days = (1..m.lengthOfMonth()).map { dom ->
            val date = m.atDay(dom)
            var total = 0
            var taken = 0
            for (med in meds) {
                if (!med.active) continue
                if (med.createdAtEpochDay > 0 && date.toEpochDay() < med.createdAtEpochDay) continue
                val n = med.schedule.occurrencesOn(date).size
                total += n
                taken += (0 until n).count { idx ->
                    val slot = med.schedule.occurrencesOn(date)[idx].atZone(zone).toInstant().toEpochMilli()
                    logsBySlot[med.id to slot]?.action == DoseAction.TAKEN
                }
            }
            CalDay(date, total, taken)
        }
        val leading = m.atDay(1).dayOfWeek.value % 7 // Sunday-start offset

        val selSlots = buildList {
            for (med in meds) {
                if (!med.active) continue
                if (med.createdAtEpochDay > 0 && sel.toEpochDay() < med.createdAtEpochDay) continue
                for (slot in med.schedule.occurrencesOn(sel)) {
                    val slotMillis = slot.atZone(zone).toInstant().toEpochMilli()
                    val log = logsBySlot[med.id to slotMillis]
                    val status = when {
                        log?.action == DoseAction.TAKEN ->
                            if (log.actionAt > slotMillis + 60 * 60_000L) SlotStatus.LATE else SlotStatus.TAKEN
                        log?.action == DoseAction.SKIPPED -> SlotStatus.SKIPPED
                        // MISSED is only meaningful on today's timeline; past days keep the
                        // badge via the today check below (UI renders past days read-only).
                        sel == today && slotMillis <= now.toInstant().toEpochMilli() -> SlotStatus.MISSED
                        sel.isBefore(today) -> SlotStatus.MISSED
                        else -> SlotStatus.UPCOMING
                    }
                    add(CalSlot(slotMillis, med, status))
                }
            }
        }.sortedBy { it.slotMillis }

        CalendarState(
            month = m,
            leadingBlanks = leading,
            days = days,
            selected = sel,
            selectedSlots = selSlots,
            clock24h = settings.clock24h,
            today = today,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        CalendarState(YearMonth.now(), 0, emptyList(), LocalDate.now(), emptyList(), false, LocalDate.now()),
    )

    fun prevMonth() {
        month.value = month.value.minusMonths(1)
        selected.value = month.value.atDay(1)
    }

    /** ux27 B2d: forward nav is future-bound — never past current month + 12. */
    fun nextMonth() {
        val next = month.value.plusMonths(1)
        if (next.isAfter(YearMonth.now().plusMonths(12))) return
        month.value = next
        selected.value = month.value.atDay(1)
    }

    /** ux27 B2c: 'Today' chip jump — back to the current month, today selected. */
    fun goToday() {
        month.value = YearMonth.now()
        selected.value = LocalDate.now()
    }

    fun select(date: LocalDate) {
        selected.value = date
    }

    /** Snackbar feedback for slot actions (with Undo). */
    data class Snack(val message: String, val undoMedId: Long = -1, val undoSlot: Long = -1)

    private val _snack = kotlinx.coroutines.flow.MutableSharedFlow<Snack>(extraBufferCapacity = 8)
    val snack: kotlinx.coroutines.flow.SharedFlow<Snack> = _snack

    fun setSlot(med: Medication, slotMillis: Long, action: DoseAction) {
        viewModelScope.launch {
            val (written, stockAfter) = container.repository.logDose(med, slotMillis, action)
            if (written) {
                // ux33 F4/F8: honest verbs — skip stops reminders, take shows stock.
                val verb = when {
                    action == DoseAction.TAKEN -> "taken" + (stockAfter?.let { " - $it left" } ?: "")
                    else -> "skipped - won't remind again"
                }
                _snack.emit(Snack("${med.name} $verb", med.id, slotMillis))
            } else {
                _snack.emit(Snack("Already logged"))
            }
        }
    }

    fun undo(medId: Long, slotMillis: Long) {
        viewModelScope.launch {
            val reverted = container.repository.undoDose(medId, slotMillis)
            _snack.emit(
                Snack(if (reverted) "Entry reverted — stock restored" else "Nothing to undo"),
            )
        }
    }
}
