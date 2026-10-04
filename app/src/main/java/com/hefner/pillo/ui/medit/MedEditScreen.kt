package com.hefner.pillo.ui.medit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hefner.pillo.domain.ScheduleType
import com.hefner.pillo.ui.util.MedIcons
import com.hefner.pillo.ui.util.TimeFmt
import java.time.DayOfWeek
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedEditScreen(medId: Long, onDone: () -> Unit) {
    val vm: MedEditViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = remember { MedEditViewModelFactory(medId) },
    )
    val form by vm.form.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val settings by vm.settingsFlow.collectAsStateWithLifecycle()

    LaunchedEffect(saved) { if (saved) onDone() }

    var showTimePicker by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf(false) }

    // Back must not silently drop edits: when the form differs from the loaded
    // snapshot, system Back / top-bar Cancel ask first.
    val dirty = form.loaded && vm.isDirty(form)
    var showDiscard by remember { mutableStateOf(false) }
    BackHandler(enabled = dirty) { showDiscard = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (medId == 0L) "New medication" else "Edit medication") },
                navigationIcon = {
                    TextButton(onClick = { if (dirty) showDiscard = true else onDone() }) { Text("Cancel") }
                },
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Button(
                    onClick = { vm.save() },
                    // Always enabled while loaded: a blocked Save must explain itself,
                    // not guess at a disabled state the user can't interpret.
                    enabled = form.loaded,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Save") }
                if (medId > 0) {
                    TextButton(
                        onClick = { pendingDelete = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
    ) { padding ->
        if (!form.loaded) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (vm.saveError != null) {
                Text(
                    vm.saveError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            OutlinedTextField(
                value = form.name,
                onValueChange = { v -> vm.update { it.copy(name = v) } },
                label = { Text("Name *") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = form.strength,
                    onValueChange = { v -> vm.update { it.copy(strength = v) } },
                    label = { Text("Strength (e.g. 10 mg)") },
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = form.amountText,
                    onValueChange = { v -> vm.update { it.copy(amountText = v) } },
                    label = { Text("Dose amount") },
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = form.notes,
                onValueChange = { v -> vm.update { it.copy(notes = v) } },
                label = { Text("Notes") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )

            Text("Color", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MedEditViewModel.PilloColors.forEachIndexed { idx, argb ->
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color(argb), CircleShape)
                            .border(
                                width = if (form.colorIdx == idx) 3.dp else 0.dp,
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape,
                            )
                            .clickable { vm.update { it.copy(colorIdx = idx) } },
                    )
                }
            }

            Text("Icon", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MedIcons.ALL.take(5).forEach { entry ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    if (form.iconKey == entry.key) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent,
                                    CircleShape,
                                )
                                .clickable { vm.update { it.copy(iconKey = entry.key) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                entry.icon,
                                contentDescription = entry.label,
                                tint = if (form.iconKey == entry.key) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(entry.label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MedIcons.ALL.drop(5).forEach { entry ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    if (form.iconKey == entry.key) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent,
                                    CircleShape,
                                )
                                .clickable { vm.update { it.copy(iconKey = entry.key) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                entry.icon,
                                contentDescription = entry.label,
                                tint = if (form.iconKey == entry.key) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(entry.label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Text("Schedule", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScheduleType.entries.forEach { type ->
                    FilterChip(
                        selected = form.scheduleType == type,
                        onClick = { vm.update { it.copy(scheduleType = type) } },
                        label = { Text(type.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            when (form.scheduleType) {
                ScheduleType.PRN -> Text(
                    "As-needed: no alarms; you log doses manually from Today.",
                    style = MaterialTheme.typography.bodySmall,
                )
                else -> {
                    Text("Reminder times", style = MaterialTheme.typography.titleSmall)
                    form.times.sorted().forEach { t ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(TimeFmt.format(t, settings.clock24h), fontWeight = FontWeight.Medium)
                            TextButton(onClick = {
                                vm.update { it.copy(times = it.times - t) }
                            }) { Text("Remove") }
                        }
                    }
                    TextButton(onClick = { showTimePicker = true }) { Text("+ Add time") }
                    if (form.scheduleType == ScheduleType.WEEKLY) {
                        Text(
                            "Days of week",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (form.days.isEmpty()) MaterialTheme.colorScheme.error else androidx.compose.material3.LocalContentColor.current,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                        ) {
                            DayOfWeek.entries.forEach { d ->
                                FilterChip(
                                    selected = d in form.days,
                                    onClick = {
                                        vm.update {
                                            it.copy(
                                                days = if (d in it.days) it.days - d else it.days + d,
                                            )
                                        }
                                    },
                                    label = { Text(d.name.take(3)) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                        if (form.days.isEmpty()) {
                            Text(
                                "Pick at least one day",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    if (form.scheduleType == ScheduleType.INTERVAL) {
                        Text("Repeat every N days (starting today)", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = form.daysText,
                            onValueChange = { v -> vm.update { it.copy(daysText = v) } },
                            label = { Text("Days") },
                            modifier = Modifier.width(140.dp),
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Track pill stock", style = MaterialTheme.typography.titleSmall)
                Switch(
                    checked = form.stockEnabled,
                    onCheckedChange = { v -> vm.update { it.copy(stockEnabled = v) } },
                )
            }
            if (form.stockEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = form.stockText,
                        onValueChange = { v -> vm.update { it.copy(stockText = v) } },
                        label = { Text("Units left") },
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = form.thresholdText,
                        onValueChange = { v -> vm.update { it.copy(thresholdText = v) } },
                        label = { Text("Refill at") },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (medId > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Active", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = form.active,
                        onCheckedChange = { v -> vm.update { it.copy(active = v) } },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your edits to this medication will be lost.") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscard = false
                    onDone()
                }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDiscard = false }) { Text("Keep editing") }
            },
        )
    }

    if (pendingDelete) {
        AlertDialog(
            onDismissRequest = { pendingDelete = false },
            title = { Text("Delete ${form.name.ifBlank { "this medication" }}?") },
            text = { Text("Its schedule and dose history will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = false
                    vm.delete(onDone)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = false }) { Text("Cancel") }
            },
        )
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(is24Hour = settings.clock24h)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val t = LocalTime.of(pickerState.hour, pickerState.minute)
                    vm.update { it.copy(times = (it.times + t).distinct()) }
                    showTimePicker = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } },
            text = { TimePicker(state = pickerState) },
        )
    }
}

class MedEditViewModelFactory(private val medId: Long) :
    androidx.lifecycle.ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
        val app = com.hefner.pillo.PilloApp.get()!!
        return MedEditViewModel(app, medId) as T
    }
}
