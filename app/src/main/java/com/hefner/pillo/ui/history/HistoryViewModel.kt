package com.hefner.pillo.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hefner.pillo.PilloApp
import com.hefner.pillo.domain.Adherence
import com.hefner.pillo.domain.DayAdherence
import com.hefner.pillo.domain.DoseLog
import com.hefner.pillo.ui.util.TimeFmt
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class LogRow(val log: DoseLog, val dayLabel: String, val timeLabel: String)

/** History list status filter (PRN = self-logged as-needed doses). */
enum class StatusFilter { TAKEN, SKIPPED, SNOOZED, EXPIRED, PRN }

data class HistoryState(
    val loading: Boolean = true,
    val streak: Int = 0,
    val percent: Int = 100,
    val rows: List<LogRow> = emptyList(),
    val clock24h: Boolean = false,
    /** Active filters (null = show everything). */
    val filterMedId: Long? = null,
    val filterStatus: StatusFilter? = null,
    /** (id, name) for every med present in history — drives the med filter chips. */
    val medOptions: List<Pair<Long, String>> = emptyList(),
)

class HistoryViewModel(app: Application) : AndroidViewModel(app) {

    private val container = requireNotNull(PilloApp.get()).container

    private val dayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d")

    /** Snackbar feedback (undo feedback only; the Undo action stays inline per row). */
    data class Snack(val message: String)

    private val _snack = MutableSharedFlow<Snack>(extraBufferCapacity = 8)
    val snack: SharedFlow<Snack> = _snack

    private val filterMedId = MutableStateFlow<Long?>(null)
    private val filterStatus = MutableStateFlow<StatusFilter?>(null)

    fun setMedFilter(medId: Long?) {
        filterMedId.value = medId
    }

    fun setStatusFilter(filter: StatusFilter?) {
        filterStatus.value = filter
    }

    /** Undoes a dose action (scheduled or PRN — PRN rows key on their action millis). */
    fun undo(log: DoseLog) {
        viewModelScope.launch {
            val reverted = container.repository.undoDose(log.medId, log.scheduledAt)
            _snack.emit(Snack(if (reverted) "Entry reverted — stock restored" else "Nothing to undo"))
        }
    }

    // 90-day rolling window (iter18 R2): bounds the streamed log set; re-filters per
    // emission stay cheap. Adherence window (30d) is fully covered.
    private val historyWindowSince: Long = System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000

    val state: StateFlow<HistoryState> = combine(
        container.repository.observeAllMeds(),
        container.repository.observeLogsSince(historyWindowSince),
        container.settings.flow,
        filterMedId,
        filterStatus,
    ) { meds, logs, settings, medFilter, statusFilter ->
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val days: List<DayAdherence> = Adherence.windowDays(meds, logs, today, zone)
        // Filters apply to the row list only; streak/adherence stay global.
        val visible = logs.filter { log ->
            (medFilter == null || log.medId == medFilter) &&
                when (statusFilter) {
                    null -> true
                    StatusFilter.PRN -> log.prn
                    else -> !log.prn && log.action.name == statusFilter.name
                }
        }
        HistoryState(
            loading = false,
            streak = Adherence.currentStreak(days),
            percent = Adherence.percent(days),
            rows = visible.map { log ->
                val at = Instant.ofEpochMilli(log.actionAt).atZone(zone)
                LogRow(log, at.toLocalDate().format(dayFmt), TimeFmt.format(log.actionAt, settings.clock24h))
            },
            clock24h = settings.clock24h,
            filterMedId = medFilter,
            filterStatus = statusFilter,
            medOptions = logs.map { it.medId to it.medName }.distinct().sortedBy { it.second },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryState())
}
