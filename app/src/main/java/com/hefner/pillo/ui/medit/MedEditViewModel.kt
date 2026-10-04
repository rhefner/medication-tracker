package com.hefner.pillo.ui.medit

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hefner.pillo.PilloApp
import com.hefner.pillo.data.MedicationEntity
import com.hefner.pillo.data.SettingsStore
import com.hefner.pillo.domain.ScheduleCodec
import com.hefner.pillo.domain.ScheduleType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

data class MedForm(
    val id: Long = 0,
    val name: String = "",
    val strength: String = "",
    /** Raw text fields: bound verbatim to the text fields, parsed+validated on save. */
    val amountText: String = "1",
    val notes: String = "",
    val colorIdx: Int = 0,
    val iconKey: String = "pill",
    val scheduleType: ScheduleType = ScheduleType.DAILY,
    val times: List<LocalTime> = listOf(LocalTime.of(8, 0)),
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val daysText: String = "2",
    val stockEnabled: Boolean = false,
    val stockText: String = "0",
    val thresholdText: String = "5",
    val active: Boolean = true,
    val loaded: Boolean = false,
    /** Interval anchor loaded from the stored schedule (null for new meds / non-interval). */
    val anchorEpochDay: Long? = null,
)

class MedEditViewModel(app: Application, private val medId: Long) : AndroidViewModel(app) {

    private val container = requireNotNull(PilloApp.get()).container

    private val _form = MutableStateFlow(MedForm(id = medId, loaded = medId == 0L))
    val form: StateFlow<MedForm> = _form.asStateFlow()

    /** Snapshot of the form as loaded from storage (null until loaded). Drives the
     * Back-from-editor discard confirm: dirty = current form differs from this snapshot. */
    private var snapshot: MedForm? = if (medId == 0L) MedForm(id = medId, loaded = true) else null

    fun isDirty(f: MedForm): Boolean = snapshot != null && f != snapshot

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    /** Surfaced as inline red error in the editor; cleared on any field change / save attempt. */
    var saveError by mutableStateOf<String?>(null)
        private set

    /** Live settings snapshot for the editor UI (clock format). */
    val settingsFlow: StateFlow<SettingsStore.Snapshot> = container.settings.flow

    init {
        if (medId > 0) {
            viewModelScope.launch {
                val med = container.repository.getMed(medId) ?: run {
                    _form.value = _form.value.copy(loaded = true)
                    snapshot = _form.value
                    return@launch
                }
                val entity = container.repository.getEntity(medId)
                val schedule = med.schedule
                val loaded = MedForm(
                    id = med.id,
                    name = med.name,
                    strength = med.strength,
                    amountText = med.amount,
                    notes = med.notes,
                    colorIdx = PilloColors.indexOf(med.colorArgb).coerceAtLeast(0),
                    iconKey = med.iconKey,
                    scheduleType = schedule.type,
                    times = schedule.times.ifEmpty { listOf(LocalTime.of(8, 0)) },
                    days = schedule.daysOfWeek.ifEmpty { DayOfWeek.entries.toSet() },
                    daysText = (if (schedule.intervalDays < 1) 2 else schedule.intervalDays).toString(),
                    stockEnabled = med.stockTrackingEnabled,
                    stockText = med.stockCount.toString(),
                    thresholdText = med.refillThreshold.toString(),
                    active = med.active,
                    loaded = true,
                    anchorEpochDay = med.schedule.anchor?.toEpochDay(),
                )
                snapshot = loaded
                _form.value = loaded
            }
        }
    }

    fun update(transform: (MedForm) -> MedForm) {
        saveError = null
        _form.value = transform(_form.value)
    }

    fun save() {
        saveError = null
        val f = _form.value
        if (f.name.isBlank()) { saveError = "Name is required"; return }
        if (f.scheduleType == ScheduleType.WEEKLY && f.days.isEmpty()) { saveError = "Pick at least one day"; return }
        // Parse/validate raw text fields; surface errors instead of silently coercing.
        val amountVal = FormFields.parseAmount(f.amountText) ?: run {
            saveError = "Invalid amount"; return
        }
        val daysVal = FormFields.parseDays(f.daysText) ?: run { saveError = "Invalid interval length"; return }
        val stockVal = FormFields.parseCount(f.stockText) ?: run { saveError = "Invalid stock count"; return }
        val thresholdVal = FormFields.parseCount(f.thresholdText) ?: run { saveError = "Invalid refill threshold"; return }
        viewModelScope.launch {
            val type = f.scheduleType
            val times = if (type == ScheduleType.PRN) emptyList() else f.times
            val days = if (type == ScheduleType.WEEKLY) f.days else emptySet()
            // Preserve the original interval anchor when editing (re-anchoring every
            // edit would shift the whole interval grid); new meds anchor to today.
            val anchor = if (type == ScheduleType.INTERVAL) {
                f.anchorEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now()
            } else {
                null
            }
            val entity = MedicationEntity(
                id = f.id,
                name = f.name.trim(),
                strength = f.strength.trim(),
                amount = if (f.amountText.isBlank()) "1" else amountVal.toString(),
                notes = f.notes.trim(),
                colorArgb = PilloColors[f.colorIdx],
                iconKey = f.iconKey,
                active = f.active,
                scheduleType = type.name,
                timesCsv = ScheduleCodec.encodeTimes(times),
                daysBits = ScheduleCodec.encodeDays(days),
                intervalDays = daysVal,
                anchorEpochDay = ScheduleCodec.encodeAnchor(anchor),
                stockTrackingEnabled = f.stockEnabled,
                stockCount = stockVal,
                refillThreshold = thresholdVal,
            )
            container.repository.saveMedication(entity)
            _saved.value = true
        }
    }

    fun delete(onDone: () -> Unit) {
        if (_form.value.id <= 0) {
            onDone(); return
        }
        viewModelScope.launch {
            container.repository.deleteMedication(_form.value.id)
            _saved.value = true
            onDone()
        }
    }

    companion object {
        val PilloColors = listOf(
            0xFF6750A4L, 0xFF386A20L, 0xFFB3261EL, 0xFF7D5260L,
            0xFF006A60L, 0xFF0B57D0L, 0xFF7A5900L,
        )
    }
}
