package com.hefner.pillo.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hefner.pillo.PilloApp
import com.hefner.pillo.data.SettingsStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val container = requireNotNull(PilloApp.get()).container

    val settings: StateFlow<SettingsStore.Snapshot> = container.settings.flow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.settings.snapshot)

    fun setSnoozeDefault(minutes: Int) {
        viewModelScope.launch { container.settings.setSnoozeDefault(minutes) }
    }

    fun setAutoSnoozeInCall(enabled: Boolean) {
        viewModelScope.launch { container.settings.setAutoSnoozeInCall(enabled) }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { container.settings.setThemeMode(mode) }
    }

    fun setClock24h(enabled: Boolean) {
        viewModelScope.launch { container.settings.setClock24h(enabled) }
    }

    fun setAlarmSoundUri(uri: String) {
        viewModelScope.launch { container.settings.setAlarmSoundUri(uri) }
    }

    /**
     * Writes the full dose log (and a meds summary) as CSV to the SAF-picked URI.
     * Blocking I/O is fine here: the launcher callback runs off the UI thread and
     * datasets are small (personal med history).
     */
    fun exportCsv(context: android.content.Context, uri: android.net.Uri) {
        val meds = kotlinx.coroutines.runBlocking { container.repository.getAllMeds() }
        val logs = kotlinx.coroutines.runBlocking { container.repository.getAllLogs() }
        val zone = java.time.ZoneId.systemDefault()
        val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.bufferedWriter().use { w ->
                w.appendLine("# medications")
                w.appendLine("name,strength,amount,active,scheduleType,stockCount,refillThreshold")
                for (m in meds) {
                    w.appendLine(
                        listOf(
                            m.name, m.strength, m.amount,
                            m.active.toString(), m.schedule.type.name,
                            m.stockCount.toString(), m.refillThreshold.toString(),
                        ).joinToString(",") { v -> "\"" + v.replace("\"", "\"\"") + "\"" },
                    )
                }
                w.appendLine()
                w.appendLine("# dose_log")
                w.appendLine("scheduledAt,takenAt,med,action,prn")
                val nameById = meds.associate { it.id to it.name }
                for (l in logs.sortedBy { it.actionAt }) {
                    val sched = if (l.scheduledAt > 0) {
                        java.time.Instant.ofEpochMilli(l.scheduledAt).atZone(zone).format(fmt)
                    } else ""
                    val taken = java.time.Instant.ofEpochMilli(l.actionAt).atZone(zone).format(fmt)
                    w.appendLine(
                        listOf(
                            sched, taken, nameById[l.medId] ?: "med#${l.medId}",
                            l.action.name, l.prn.toString(),
                        ).joinToString(",") { v -> "\"" + v.replace("\"", "\"\"") + "\"" },
                    )
                }
            }
        } ?: error("Could not open output stream")
    }
}
