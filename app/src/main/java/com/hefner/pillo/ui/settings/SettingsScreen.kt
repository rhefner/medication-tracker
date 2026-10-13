package com.hefner.pillo.ui.settings

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Upload
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.hefner.pillo.ui.components.PanelStrip
import com.hefner.pillo.ui.components.PanelRow
import com.hefner.pillo.ui.components.RowGroupPanel
import com.hefner.pillo.ui.components.panelRow
import com.hefner.pillo.ui.components.SectionHeader
import com.hefner.pillo.ui.theme.pilloGroupGap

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

    // ux31 F2: in-app preview of the chosen alarm sound (pick was blind before).
    // Empty setting = system default: preview falls back to the default alarm URI.
    val previewUriString = settings.alarmSoundUri.takeIf { it.isNotBlank() }
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.toString()
    val previewRingtone = remember(previewUriString) {
        previewUriString?.let {
            runCatching { RingtoneManager.getRingtone(context, android.net.Uri.parse(it)) }.getOrNull()
        }
    }
    var previewPlaying by remember(previewUriString) { mutableStateOf(false) }
    // ux31 F2: auto-stop safety — if the user leaves the screen mid-preview (or
    // never taps Stop), stop after 10s and on dispose. No public "playback done"
    // callback exists below API 28, so a bounded preview window is the honest fix.
    val previewScope = androidx.compose.runtime.rememberCoroutineScope()
    var previewJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    DisposableEffect(previewUriString) {
        onDispose {
            previewJob?.cancel()
            runCatching { previewRingtone?.stop() }
        }
    }

    // ux31 F1a: battery-optimization state (aggressive OEM killers silently kill alarms).
    val batteryOptExempt = remember {
        val pm = context.getSystemService(android.content.Context.POWER_SERVICE)
            as? android.os.PowerManager
        runCatching { pm?.isIgnoringBatteryOptimizations(context.packageName) == true }
            .getOrDefault(false)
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
        // ux30 E2b: Short like every other screen (was default Long).
        scope.launch { snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short) }
    }
    // ux30 E3b: Import asks for confirmation before opening the SAF picker.
    var showImportDialog by remember { mutableStateOf(false) }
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
                    // ux30 E3c: humanized — no raw exception text in the snackbar.
                    .getOrElse { "Import failed — check the file is a Pillo export" }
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
            // ux39 issue 4 (2) (vs play-07): Settings was the lattice's third dialect
            // (12dp). It takes the group gap now, so a header->panel gap is one fact
            // across all five screens instead of a per-file habit.
            verticalArrangement = Arrangement.spacedBy(pilloGroupGap()),
        ) {
            // ux37 issue 0 (vs play-04/07): Settings' named groups render in the
            // panel grammar too — the same 20dp surface and (where the group is a
            // list of preference rows) hairlines between rows, so an Appearance
            // group, a Meds bucket and a day panel are one object. Control groups
            // are ONE row carrying their controls: a hairline means "a row boundary",
            // so it is never drawn inside a control strip.
            SectionHeader("Appearance")
            PanelStrip {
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
            PanelStrip {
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
                        // ux31 F2: audition the tone before you commit to it.
                        if (previewRingtone != null) {
                            TextButton(onClick = {
                                val r = previewRingtone
                                if (r != null) {
                                    previewJob?.cancel()
                                    if (previewPlaying) {
                                        runCatching { r.stop() }
                                        previewPlaying = false
                                    } else {
                                        runCatching { r.play() }
                                        previewPlaying = true
                                        previewJob = previewScope.launch {
                                            kotlinx.coroutines.delay(10_000)
                                            runCatching { r.stop() }
                                            previewPlaying = false
                                        }
                                    }
                                }
                            }) { Text(if (previewPlaying) "Stop" else "Preview") }
                        }
                    }

                    // ux31 F1a: battery-optimization row — deep-link into the system
                    // exemption dialog on OEMs whose battery killer delays alarm alarms.
                    Column {
                        Text("Battery optimization", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Allow alarms to fire reliably on aggressive OEMs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            if (batteryOptExempt) {
                                showSnack("Battery optimization already exempt ✓")
                            } else {
                                val intent = Intent(
                                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    android.net.Uri.fromParts("package", context.packageName, null),
                                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                runCatching { context.startActivity(intent) }
                                    .onFailure { showSnack("Battery settings not available on this device") }
                            }
                        }) { Text(if (batteryOptExempt) "Already exempt ✓" else "Check") }
                    }
                }
            }

            SectionHeader("Behavior")
            PanelStrip {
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
            // ux30 E3a: ListItem-style rows (icon + title + scope subtitle).
            // ux37 issue 0 (vs play-07): these ARE preference rows, so they divide
            // with hairlines inside one panel instead of floating as two stacked
            // strips with only padding between them.
            // ux38 issue 0: these rows carry their OWN onClick (SAF launchers), so
            // they stay plain content inside the panel — the row-level chevron would
            // advertise a destination that the picker dialog is not.
            RowGroupPanel(
                rows = listOf(
                    panelRow(Modifier) {
                        BackupRow(
                            icon = { Icon(Icons.Default.Upload, contentDescription = null) },
                            title = "Export CSV",
                            subtitle = "Schedules + dose log as CSV",
                            onClick = {
                                exportCsv.launch("pillo-export-${System.currentTimeMillis()}.csv")
                            },
                        )
                    },
                    panelRow(Modifier) {
                        BackupRow(
                            icon = { Icon(Icons.Default.FileDownload, contentDescription = null) },
                            title = "Import CSV",
                            subtitle = "Merges into your current list - nothing is deleted",
                            onClick = { showImportDialog = true },
                        )
                    },
                ),
            )
            if (showImportDialog) {
                AlertDialog(
                    onDismissRequest = { showImportDialog = false },
                    title = { Text("Import CSV?") },
                    text = { Text("Merges into your current list. Nothing is deleted.") },
                    confirmButton = {
                        TextButton(onClick = {
                            showImportDialog = false
                            importCsv.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain"))
                        }) { Text("Continue") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
                    },
                )
            }

            Text(
                "Pillo (ad-free) · ${com.hefner.pillo.BuildConfig.VERSION_NAME} · all data stays on this device · no ads, no account, no internet permission.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** ux30 E3a: ListItem-style backup row — leading icon, title, bodySmall subtitle. */
@Composable
private fun BackupRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon()
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * ux36 issue 3 (vs play-04/07): deleted the third dialect (ux23 X2a's bare
 * labelMedium SemiBold). Settings groups now wear the app's one section grammar —
 * uppercase eyebrow + hairline — via ui/components/SectionHeader, so an Appearance
 * group and a Meds bucket and an editor card are the same glyph.
 *
 * ux37 issue 0 (vs play-04/07): the group SURFACES changed too. Data's preference
 * rows divide with hairlines inside one RowGroupPanel (they are rows), while the
 * control groups stay a single PanelStrip row each — a hairline between a label
 * block and its own controls would claim they are two separate rows.
 */
