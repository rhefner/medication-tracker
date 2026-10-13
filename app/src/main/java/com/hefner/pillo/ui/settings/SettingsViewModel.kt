package com.hefner.pillo.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hefner.pillo.PilloApp
import com.hefner.pillo.data.DoseLogEntity
import com.hefner.pillo.data.MedicationEntity
import com.hefner.pillo.data.SettingsStore
import kotlinx.coroutines.withContext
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

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { container.settings.setDynamicColor(enabled) }
    }

    fun setClock24h(enabled: Boolean) {
        viewModelScope.launch { container.settings.setClock24h(enabled) }
    }

    fun setAlarmSoundUri(uri: String) {
        viewModelScope.launch { container.settings.setAlarmSoundUri(uri) }
    }

    /**
     * Restores a previously exported CSV: parses the same sections/columns exportCsv
     * writes ('# medications' then '# dose_log'). Re-import is idempotent: a med row
     * whose name matches an existing medication upserts OVER that row (same id,
     * REPLACE) instead of inserting a duplicate; logs carry raw epoch-millis keys
     * so (medId, scheduledAt) round-trips exactly via insertLog REPLACE.
     * Returns a human summary (counts) for the snackbar; the whole import is ONE
     * transaction on Dispatchers.IO — all-or-nothing.
     */
    suspend fun importCsv(context: android.content.Context, uri: android.net.Uri): String =
        withContext(kotlinx.coroutines.Dispatchers.IO) {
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
            val (meds, logs, skipped) = container.repository.importAll(medRows, logRows)
            "Imported $meds meds, $logs logs; $skipped rows skipped"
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
     * suspend + Dispatchers.IO (mirrors importCsv): the launcher callback dispatches
     * on the main thread, so the DB reads and file I/O must hop off it.
     */
    suspend fun exportCsv(context: android.content.Context, uri: android.net.Uri): Unit =
        exportCsvTo(container, context, uri)

    companion object {
        /**
         * ux37 issue 6: the ONE CSV writer, now shared. History's share action points
         * this at a cache file instead of a SAF URI, so the log the user shares is
         * byte-identical to the log Settings exports — no second export format that
         * could drift, and no new permission.
         */
        suspend fun exportCsvTo(
            container: com.hefner.pillo.AppContainer,
            context: android.content.Context,
            uri: android.net.Uri,
        ): Unit = withContext(kotlinx.coroutines.Dispatchers.IO) {
        val meds = container.repository.getAllMeds()
        val logs = container.repository.getAllLogs()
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
                // Raw epoch-millis keys (no minute-format round-trip): PRN rows carry
                // scheduledAt == takenAt (actionAtMillis), matching the logDose PRN shape.
                w.appendLine("scheduledAt,takenAt,med,action,prn")
                val nameById = meds.associate { it.id to it.name }
                for (l in logs.sortedBy { it.actionAt }) {
                    w.appendLine(
                        listOf(
                            l.scheduledAt.toString(), l.actionAt.toString(),
                            nameById[l.medId] ?: "med#${l.medId}",
                            l.action.name, l.prn.toString(),
                        ).joinToString(",") { v -> "\"" + v.replace("\"", "\"\"") + "\"" },
                    )
                }
            }
        } ?: error("Could not open output stream")
        }
    }
}
