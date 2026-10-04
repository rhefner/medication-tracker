package com.hefner.pillo.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hefner.pillo.PilloApp
import com.hefner.pillo.domain.Adherence
import com.hefner.pillo.domain.DayAdherence
import com.hefner.pillo.domain.DoseLog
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

data class HistoryState(
    val loading: Boolean = true,
    val streak: Int = 0,
    val percent: Int = 100,
    val rows: List<LogRow> = emptyList(),
)

class HistoryViewModel(app: Application) : AndroidViewModel(app) {

    private val container = requireNotNull(PilloApp.get()).container

    private val dayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d")
    private val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    /** Undoes a scheduled dose action (PRN logs are not undoable). */
    fun undo(log: DoseLog) {
        viewModelScope.launch { container.repository.undoDose(log.medId, log.scheduledAt) }
    }

    val state: StateFlow<HistoryState> = combine(
        container.repository.observeAllMeds(),
        container.repository.observeLogsSince(System.currentTimeMillis() - 31L * 24 * 3600_000),
    ) { meds, logs ->
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val days: List<DayAdherence> = Adherence.windowDays(meds, logs, today, zone)
        HistoryState(
            loading = false,
            streak = Adherence.currentStreak(days),
            percent = Adherence.percent(days),
            rows = logs.map { log ->
                val at = Instant.ofEpochMilli(log.actionAt).atZone(zone)
                LogRow(log, at.toLocalDate().format(dayFmt), at.format(timeFmt))
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryState())
}
