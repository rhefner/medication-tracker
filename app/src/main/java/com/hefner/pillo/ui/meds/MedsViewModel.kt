package com.hefner.pillo.ui.meds

import com.hefner.pillo.ui.util.intervalDaysPhrase
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hefner.pillo.PilloApp
import com.hefner.pillo.domain.Medication
import com.hefner.pillo.domain.ScheduleType
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

data class MedRow(
    val med: Medication,
    val scheduleSummary: String,
)

data class MedsState(
    val loading: Boolean = true,
    val rows: List<MedRow> = emptyList(),
    val clock24h: Boolean = false,
)

class MedsViewModel(app: Application) : AndroidViewModel(app) {

    private val container = requireNotNull(PilloApp.get()).container

    /** Snackbar feedback after destructive actions (no undo this iteration). */
    data class Snack(val message: String)

    private val _snack = kotlinx.coroutines.flow.MutableSharedFlow<Snack>(extraBufferCapacity = 8)
    val snack: kotlinx.coroutines.flow.SharedFlow<Snack> = _snack

    private val timeFmt24 = DateTimeFormatter.ofPattern("HH:mm")
    private val timeFmt12 = DateTimeFormatter.ofPattern("h:mm a")

    val state: StateFlow<MedsState> = combine(
        container.repository.observeAllMeds(),
        container.settings.flow,
    ) { meds, settings ->
        val fmt = if (settings.clock24h) timeFmt24 else timeFmt12
        MedsState(
            loading = false,
            rows = meds
                .sortedWith(compareByDescending<Medication> { it.active }.thenBy { it.name.lowercase() })
                .map { MedRow(it, summarize(it, fmt)) },
            clock24h = settings.clock24h,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MedsState())

    private fun summarize(med: Medication, fmt: DateTimeFormatter): String {
        val s = med.schedule
        return when (s.type) {
            ScheduleType.PRN -> "As needed"
            ScheduleType.DAILY -> "Daily at " + s.times.joinToString(", ") { it.format(fmt) }
            ScheduleType.WEEKLY -> {
                val days = s.daysOfWeek
                    .sortedBy { it.value }
                    .joinToString(", ") { it.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() } }
                if (days.isBlank()) "Weekly" else "$days at " + s.times.joinToString(", ") { it.format(fmt) }
            }
            ScheduleType.INTERVAL -> "${intervalDaysPhrase(s.intervalDays)} at " +
                s.times.joinToString(", ") { it.format(fmt) }
        }
    }

    /**
     * ux38 issue 3 (2): the past-dose entry, on the surface that lists the meds. One
     * write path (Repository.logManualPastDose), same as History's, so a back-fill is
     * never a second way to lie about a day. (5) names the DOSE in the toast.
     */
    fun logPastDose(medId: Long, day: java.time.LocalDate, time: java.time.LocalTime) {
        viewModelScope.launch {
            val slotMillis = java.time.ZonedDateTime
                .of(day, time, java.time.ZoneId.systemDefault())
                .toInstant().toEpochMilli()
            val (written, stockAfter) =
                container.repository.logManualPastDose(medId, slotMillis, System.currentTimeMillis())
            if (!written) {
                _snack.emit(Snack("Already logged for that slot"))
                return@launch
            }
            val name = container.repository.getMed(medId)?.name ?: "Dose"
            val label = day.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))
            val suffix = stockAfter?.let { " - $it left" } ?: ""
            _snack.emit(Snack("$name logged for $label$suffix — not counted in the streak"))
        }
    }

    fun delete(id: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            val name = container.repository.getEntity(id)?.name ?: "medication"
            container.repository.deleteMedication(id)
            _snack.emit(Snack("Deleted $name — schedule and history removed"))
            onDone()
        }
    }
}

private fun <T1, T2, R> combine(
    a: kotlinx.coroutines.flow.Flow<T1>,
    b: kotlinx.coroutines.flow.Flow<T2>,
    transform: suspend (T1, T2) -> R,
): kotlinx.coroutines.flow.Flow<R> =
    kotlinx.coroutines.flow.combine(a, b) { x, y -> transform(x, y) }
