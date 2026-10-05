package com.hefner.pillo.ui.settings

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hefner.pillo.data.SettingsStore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel = viewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val ringtonePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data
                ?.getParcelableExtra<android.net.Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            viewModel.setAlarmSoundUri(uri?.toString() ?: "")
        }
    }

    fun pickAlarmSound() {
        val current: android.net.Uri? = settings.alarmSoundUri.takeIf { it.isNotBlank() }
            ?.let { runCatching { android.net.Uri.parse(it) }.getOrNull() }
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Pick alarm sound")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current)
        }
        ringtonePicker.launch(intent)
    }

    // CSV export/import via the Storage Access Framework — no storage permission needed.
    var exportMessage by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<String?>(null)
    }
    val snackbarHostState = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun showSnack(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }
    val exportCsv = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = runCatching { viewModel.exportCsv(context, uri) }.isSuccess
                showSnack(if (ok) "Export complete" else "Export failed")
            }
        }
    }
    val importCsv = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val summary = runCatching { viewModel.importCsv(context, uri) }
                    .getOrElse { "Import failed: ${it.message}" }
                showSnack(summary)
            }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings") }) },
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ux23 X2a: section headers above the card groups (labelMedium SemiBold).
            SectionHeader("Appearance")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Theme", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsStore.THEME_MODES.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(SettingsStore.THEME_LABELS.getValue(mode)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    Text("Clock", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(false, true).forEach { h24 ->
                            FilterChip(
                                selected = settings.clock24h == h24,
                                onClick = { viewModel.setClock24h(h24) },
                                label = { Text(SettingsStore.CLOCK_LABELS.getValue(h24)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    // ux22 W1: Material You dynamic color (Android 12+ only; hidden below).
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Dynamic color (Material You)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Use your wallpaper-based system colors instead of the " +
                                        "default green palette. Restarts the app's colors " +
                                        "everywhere, including the home-screen widget.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = settings.dynamicColor,
                                onCheckedChange = { viewModel.setDynamicColor(it) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            SectionHeader("Reminders")
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Default snooze", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsStore.SNOOZE_OPTIONS.forEach { minutes ->
                            FilterChip(
                                selected = settings.snoozeDefaultMinutes == minutes,
                                onClick = { viewModel.setSnoozeDefault(minutes) },
                                label = { Text("$minutes min") },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    // ux23 X2b: was a dead one-child Row — now a proper label +
                    // current-value row (title above, value underneath).
                    Column {
                        Text("Alarm sound", style = MaterialTheme.typography.titleSmall)
                        Text(
                            settings.alarmSoundUri.substringAfterLast('/')
                                .ifBlank { "System default alarm sound" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { pickAlarmSound() }) { Text("Choose…") }
                        if (settings.alarmSoundUri.isNotBlank()) {
                            TextButton(onClick = { viewModel.setAlarmSoundUri("") }) { Text("System default") }
                        }
                    }
                }
            }

            SectionHeader("Behavior")
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto-snooze during calls", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Works on older Android versions: from Android 12 the system " +
                                "blocks call-state access for normal apps, so this can " +
                                "no longer detect an ongoing call.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.autoSnoozeInCall,
                        onCheckedChange = { viewModel.setAutoSnoozeInCall(it) },
                    )
                }
            }
            SectionHeader("Data")
            // ux23 X2a: Data actions get their own card under the Data header.
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        exportCsv.launch("pillo-export-${System.currentTimeMillis()}.csv")
                    }) { Text("Export data (CSV)") }
                    TextButton(onClick = { importCsv.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain")) }) {
                        Text("Import data (CSV)")
                    }
                }
            }

            Text(
                "Pillo (ad-free) · ${com.hefner.pillo.BuildConfig.VERSION_NAME} · all data stays on this device · no ads, no account, no internet permission.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** ux23 X2a: section header above each settings card group. */
@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp),
    )
}
