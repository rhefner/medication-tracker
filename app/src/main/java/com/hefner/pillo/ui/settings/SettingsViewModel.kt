package com.hefner.pillo.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hefner.pillo.PilloApp
import com.hefner.pillo.data.DoseLogEntity
import com.hefner.pillo.data.MedicationEntity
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
     * Restores a previously exported CSV: parses the same sections/columns exportCsv
     * writes ('# medications' then '# dose_log'), re-inserts meds preserving ids
     * (REPLACE semantics) and logs via insertLog REPLACE — idempotent thanks to the
     * v2 unique index on (medId, scheduledAt).
     */
    fun importCsv(context: android.content.Context, uri: android.net.Uri) {
        val text = context.contentResolver.openInputStream(uri)?.use {
            it.bufferedReader().readText()
        } ?: error("Could not open input stream")
        var section = ""
        val medRows = mutableListOf<List<String>>()
        val logRows = mutableListOf<List<String>>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) {
                if (line.startsWith("# medications")) section = "meds"
                else if (line.startsWith("# dose_log")) section = "log"
                continue
            }
            if (line.startsWith("name,") || line.startsWith("scheduledAt,")) continue // header rows
            val cells = parseCsvLine(line)
            when (section) {
                "meds" -> medRows += cells
                "log" -> logRows += cells
            }
        }
        kotlinx.coroutines.runBlocking {
            for (r in medRows) {
                // name,strength,amount,active,scheduleType,stockCount,refillThreshold
                container.repository.saveMedication(
                    MedicationEntity(
                        name = r[0], strength = r[1], amount = r[2],
                        active = r[3].toBoolean(), scheduleType = r[4],
                        stockCount = r[5].toIntOrNull() ?: 0,
                        refillThreshold = r[6].toIntOrNull() ?: 5,
                    ),
                )
            }
            for (r in logRows) {
                // scheduledAt,takenAt,med,action,prn
                val zone = java.time.ZoneId.systemDefault()
                val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                val sched = if (r[0].isBlank()) -1L else java.time.LocalDateTime.parse(r[0], fmt).atZone(zone).toInstant().toEpochMilli()
                val taken = java.time.LocalDateTime.parse(r[1], fmt).atZone(zone).toInstant().toEpochMilli()
                val medId = container.repository.findMedByName(r[2])?.id ?: continue
                container.repository.insertLogReplace(
                    DoseLogEntity(
                        medId = medId, medName = r[2], scheduledAt = sched, actionAt = taken,
                        action = r[3], prn = r[4].toBoolean(),
                    ),
                )
            }
        }
    }

    /** Minimal quoted-CSV line splitter (RFC 4180 subset matching exportCsv's output). */
    private fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                inQuotes && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> { sb.append('"'); i++ }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> { out += sb.toString(); sb.clear() }
                else -> sb.append(c)
            }
            i++
        }
        out += sb.toString()
        return out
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
