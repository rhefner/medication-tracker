package com.hefner.pillo.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hefner.pillo.PilloApp
import com.hefner.pillo.data.Repository
import com.hefner.pillo.ui.settings.SettingsViewModel
import com.hefner.pillo.domain.Adherence
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.UxDecision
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

/**
 * ux37 issue 6: one row's full detail. The list row only shows name/day/time; the
 * sheet needs scheduled-vs-actual, the action, and what it did to stock — so the
 * VM resolves all four (med lookups stay inside the VM, the screen stays dumb).
 */
data class LogDetail(
    val log: DoseLog,
    val scheduledLabel: String,
    val loggedLabel: String,
    /** Human stock delta, e.g. "-1 (25 -> 24)"; null when stock is unmanaged. */
    val stockDelta: String?,
)

/** ux37 issue 6: a pickable med for the honest past-dose entry sheet. */
data class PastMedOption(val id: Long, val name: String, val amount: String, val stockCount: Int, val tracked: Boolean)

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
    /** ux45: per-day adherence over the streak's own window, oldest-first for the heat strip. */
    val heatDays: List<DayAdherence> = emptyList(),
    /** (id, name) for every med present in history — drives the med filter chips. */
    val medOptions: List<Pair<Long, String>> = emptyList(),
    /** ux37 issue 6: active meds offered by the "Add past dose" sheet. */
    val pastMedOptions: List<PastMedOption> = emptyList(),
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

    /**
     * ux37 issue 6: resolves one log into the detail sheet's data. Scheduled-vs-actual
     * is the whole point of the layer — "the row said Taken, WHEN did it say it?" —
     * and the stock delta is stated as a change, not re-derived from the log.
     */
    suspend fun detail(row: LogRow): LogDetail? {
        val log = row.log
        val zone = ZoneId.systemDefault()
        val fmt = DateTimeFormatter.ofPattern("EEE, MMM d · h:mm a")
        val scheduledLabel = if (log.scheduledAt > 0) {
            Instant.ofEpochMilli(log.scheduledAt).atZone(zone).toLocalDateTime().format(fmt)
        } else "As-needed (self-logged)"
        val loggedLabel = Instant.ofEpochMilli(log.actionAt).atZone(zone)
            .toLocalDateTime().format(fmt)
        val med = container.repository.getMed(log.medId)
        val delta: String? = if (log.action == DoseAction.TAKEN && med?.stockTrackingEnabled == true) {
            val after = com.hefner.pillo.domain.StockLogic.decrementOnTaken(true, med.amount, med.stockCount)
            val units = med.stockCount - after
            "Stock -$units (now $after)"
        } else null
        return LogDetail(log, scheduledLabel, loggedLabel, delta)
    }

    /**
     * ux37 issue 6: records an honest past dose from the sheet's (med, day, time).
     * The slot key is the day+time the user picked; actionAt is NOW, which is what
     * makes the row read as back-dated (see LogKinds) and therefore streak-invisible.
     */
    fun addPastDose(medId: Long, day: java.time.LocalDate, time: java.time.LocalTime) {
        val zone = ZoneId.systemDefault()
        val slotMillis = java.time.ZonedDateTime.of(day, time, zone).toInstant().toEpochMilli()
        viewModelScope.launch {
            val (written, stockAfter) =
                container.repository.logManualPastDose(medId, slotMillis, System.currentTimeMillis())
            // ux42 issue 1 (vs play-04): name the effect that is PERMANENT, because the
            // undo that follows will not reverse it. The decrement is real (the bottle
            // says so), but it belongs to a day this app is only remembering — so the
            // toast states it and the undo sentence states it too ("stock unchanged").
            val suffix = if (stockAfter != null) " - that take moved your bottle to $stockAfter (undo won't restock it)" else ""
            _snack.emit(
                Snack(
                    if (written) "Logged for that day$suffix - not counted in the streak"
                    else "Already logged for that slot",
                ),
            )
        }
    }

    /**
     * ux37 issue 6: shares the log. Writes the SAME CSV the Settings Data section
     * exports (one shape, no second format) into cacheDir and hands the chooser an
     * ACTION_SEND with a FileProvider URI, so the log travels without the app ever
     * asking for storage. Returns a snackbar message, or null when the chooser is up.
     */
    suspend fun shareCsv(context: android.content.Context): String? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val file = java.io.File(context.cacheDir, "pillo-history-${System.currentTimeMillis()}.csv")
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context, "${context.packageName}.fileprovider", file,
            )
            SettingsViewModel.exportCsvTo(container, context, uri)
            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                putExtra(
                    android.content.Intent.EXTRA_SUBJECT,
                    "Pillo dose log - " +
                        java.time.LocalDate.now().toString(),
                )
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(android.content.Intent.createChooser(intent, "Share dose log"))
            null
        }

    /** Undoes a dose action (scheduled or PRN — PRN rows key on their action millis). */
    fun undo(log: DoseLog) {
        viewModelScope.launch {
            // ux42 issue 1 (vs play-04): the sentence comes from the write's own outcome
            // (Repository.undoOutcomeText) — the row kind decides whether "stock" is
            // part of the claim, so no surface composes its own vocabulary.
            val outcome = container.repository.undoDose(log.medId, log.scheduledAt)
            _snack.emit(Snack(Repository.undoOutcomeText(outcome)))
        }
    }

    // ux43 issue 2 (vs play-04): the log window is ONE number now (UxDecision.LOG_WINDOW_*),
    // read by the past-dose sheet's reach, the calendar's heat and this caption's claim —
    // 90 days was three literals for one log. Bounds the streamed log set; adherence's 30d
    // window stays fully covered.
    private val historyWindowSince: Long =
        System.currentTimeMillis() - UxDecision.LOG_WINDOW_MILLIS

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
            // ux45 (vs play-04): the same window the streak reads, exposed for the
            // heat-map strip — no second adherence query, no diverging coverage.
            heatDays = days,
            rows = visible.map { log ->
                val at = Instant.ofEpochMilli(log.actionAt).atZone(zone)
                LogRow(log, at.toLocalDate().format(dayFmt), TimeFmt.format(log.actionAt, settings.clock24h))
            },
            clock24h = settings.clock24h,
            filterMedId = medFilter,
            filterStatus = statusFilter,
            medOptions = logs.map { it.medId to it.medName }.distinct().sortedBy { it.second },
            pastMedOptions = meds.filter { it.active }.map { med ->
                PastMedOption(
                    id = med.id,
                    name = med.name,
                    amount = med.amount,
                    stockCount = med.stockCount,
                    tracked = med.stockTrackingEnabled,
                )
            }.sortedBy { it.name },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryState())
}
