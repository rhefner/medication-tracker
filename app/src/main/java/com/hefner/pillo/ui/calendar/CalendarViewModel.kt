package com.hefner.pillo.ui.calendar

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hefner.pillo.PilloApp
import com.hefner.pillo.data.Repository
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.UxDecision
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
    /**
     * ux38 issue 3 (1): the slot's TAKEN row was written out of band. ux37 made the
     * streak honest about this and left the calendar crediting `scheduledAt`, so the
     * heat cell still showed a day as covered at 8:00 by an entry made at 19:30. The
     * day's arithmetic is unchanged (one slot, one log) but the cell now states why.
     */
    val backfilled: Boolean = false,
)

data class CalDay(
    val date: LocalDate,
    /**
     * ux38 issue 3 (1): the day's slots now carry their own back-fill flag, so a cell
     * can say why it is covered without re-deriving it.
     */
    val slots: List<CalSlot> = emptyList(),
    val total: Int,
    val taken: Int,
)

data class CalendarState(
    /**
     * ux38 issue 1 (1): Calendar was the only browse surface with no load state, so
     * its first frame painted a month of `total = 0` heat cells and a "the day is
     * empty, not the app" caption — an apologetic calendar. play-04's rule is that a
     * calendar is populated or silent; this flag is what makes silent possible.
     */
    val loading: Boolean = true,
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
                // ux43 issue 2 (vs play-04): the log window is ONE number. The calendar read
        // 365 days while History streamed 90 and the past-dose sheet reached 90 — three
        // literals for one log, so a route could promise coverage it did not have. The
        // calendar's heat is now the same span History captions.
        container.repository.observeLogsSince(System.currentTimeMillis() - UxDecision.LOG_WINDOW_MILLIS),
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
            val daySlots = mutableListOf<CalSlot>()
            for (med in meds) {
                if (!med.active) continue
                if (med.createdAtEpochDay > 0 && date.toEpochDay() < med.createdAtEpochDay) continue
                val n = med.schedule.occurrencesOn(date).size
                total += n
                taken += (0 until n).count { idx ->
                    val slot = med.schedule.occurrencesOn(date)[idx].atZone(zone).toInstant().toEpochMilli()
                    val log = logsBySlot[med.id to slot]
                    val isTaken = log?.action == DoseAction.TAKEN
                    if (isTaken) daySlots += CalSlot(slot, med, SlotStatus.TAKEN, log.manual)
                    isTaken
                }
            }
            // ux38 issue 3 (1): the day's own back-filled slots ride along so the
            // heat cell can state WHY a day is covered, not just that it is.
            CalDay(date, daySlots, total, taken)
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
                        // ux38 issue 3 (1): a back-filled row is always >1h past its
                        // slot (LogKinds' own rule), so it lands in LATE by this same
                        // line — the cell no longer reads as a punctual dose.
                        log?.action == DoseAction.TAKEN ->
                            if (log.actionAt > slotMillis + 60 * 60_000L) SlotStatus.LATE else SlotStatus.TAKEN
                        log?.action == DoseAction.SKIPPED -> SlotStatus.SKIPPED
                        // MISSED is only meaningful on today's timeline; past days keep the
                        // badge via the today check below (UI renders past days read-only).
                        sel == today && slotMillis <= now.toInstant().toEpochMilli() -> SlotStatus.MISSED
                        sel.isBefore(today) -> SlotStatus.MISSED
                        else -> SlotStatus.UPCOMING
                    }
                    // ux46: same-day late takes badge Late, not Back-dated — the
                    // cross-day memory is the only out-of-band kind (UxDecision).
                    val backfilled = log?.manual == true &&
                        !UxDecision.isSameDayLate(slotMillis, log!!.actionAt, zone)
                    add(CalSlot(slotMillis, med, status, backfilled))
                }
            }
        }.sortedBy { it.slotMillis }

        CalendarState(
            loading = false,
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
        CalendarState(
            loading = true,
            month = YearMonth.now(),
            leadingBlanks = 0,
            days = emptyList(),
            selected = LocalDate.now(),
            selectedSlots = emptyList(),
            clock24h = false,
            today = LocalDate.now(),
        ),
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
            // ux42 issue 1 (vs play-04): one vocabulary — the write's outcome owns the
            // sentence, including whether this row's stock effect is reversible.
            val outcome = container.repository.undoDose(medId, slotMillis)
            _snack.emit(Snack(Repository.undoOutcomeText(outcome)))
        }
    }
}
