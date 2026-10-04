package com.hefner.pillo.ui.home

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hefner.pillo.ui.util.MedIcons
import com.hefner.pillo.ui.util.StatusBadge
import com.hefner.pillo.ui.util.TimeFmt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAddMed: () -> Unit,
    onEditMed: (Long) -> Unit,
    onOpenMeds: () -> Unit,
    showOnboarding: Boolean,
    needNotif: Boolean,
    needExact: Boolean,
    onRequestNotif: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    viewModel: HomeViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Snackbar feedback for dose actions (with Undo).
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snack.collect { event ->
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = if (event.undoSlot > 0) "Undo" else null,
                duration = androidx.compose.material3.SnackbarDuration.Short,
            )
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed && event.undoSlot > 0) {
                viewModel.undo(event.undoMedId, event.undoSlot)
            }
        }
    }

    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Pillo") },
                actions = {
                    TextButton(
                        onClick = onOpenMeds,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Meds") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddMed) {
                Icon(Icons.Filled.Add, contentDescription = "Add medication")
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showOnboarding) {
                item(key = "onboarding") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Permissions needed", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Pillo needs these to ring the full-screen alarm on time.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (needNotif) {
                                    TextButton(onClick = onRequestNotif) { Text("Allow notifications") }
                                }
                                if (needExact) {
                                    TextButton(onClick = onOpenExactAlarmSettings) { Text("Allow exact alarms") }
                                }
                            }
                        }
                    }
                }
            }
            if (state.refillMeds.isNotEmpty()) {
                items(state.refillMeds, key = { "refill-${it.id}" }) { med ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEditMed(med.id) },
                    ) {
                        Text(
                            "Refill ${med.name}: ${med.stockCount} left (refill at ${med.refillThreshold})",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(14.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Next alarm", style = MaterialTheme.typography.labelMedium)
                            Text(
                                state.nextLabel ?: "None scheduled",
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text("Adherence", style = MaterialTheme.typography.labelMedium)
                            Text(
                                "${state.percent}% · streak ${state.streak}d",
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            if (state.prnMeds.isNotEmpty()) {
                item { SectionHeader("As-needed") }
                items(state.prnMeds, key = { "prn-${it.id}" }) { med ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(med.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (med.strength.isNotBlank()) {
                                    Text(med.strength, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = { viewModel.takePrn(med) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text("Log dose") }
                                IconButton(onClick = { onEditMed(med.id) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit medication")
                                }
                            }
                        }
                    }
                }
            }
            state.groups.forEach { group ->
                item(key = "hdr-${group.label}") { SectionHeader(group.label) }
                items(group.items, key = { it.slotMillis.toString() + "-" + it.med.id }) { dose ->
                    DoseRow(
                        dose = dose,
                        clock24h = state.clock24h,
                        onTake = { viewModel.take(dose.med, dose.slotMillis) },
                        onSkip = { viewModel.skip(dose.med, dose.slotMillis) },
                        onUndo = { viewModel.undo(dose.med.id, dose.slotMillis) },
                        onOpen = { onEditMed(dose.med.id) },
                    )
                }
            }
            if (state.groups.isEmpty() && !state.loading) {
                item {
                    if (state.prnMeds.isEmpty() && !state.welcomeDismissed) {
                        // First-run welcome: explain the flow and offer a clear CTA.
                        androidx.compose.material3.Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                        ) {
                            androidx.compose.foundation.layout.Column(
                                modifier = Modifier.padding(16.dp),
                            ) {
                                Text("Welcome to Pillo", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Add a medication, pick a schedule, and we'll remind you " +
                                        "with a full-screen alarm until you take it, skip it, or snooze it.",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    androidx.compose.material3.Button(onClick = onAddMed) {
                                        Text("Add your first medication")
                                    }
                                    TextButton(onClick = { viewModel.dismissWelcome() }) {
                                        Text("Dismiss")
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            if (state.prnMeds.isEmpty()) "No medications yet. Tap + to add one."
                            else "No scheduled doses today. As-needed meds are listed above.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun DoseRow(
    dose: DoseItem,
    clock24h: Boolean,
    onTake: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onOpen: () -> Unit,
) {
    val time = TimeFmt.format(dose.slotMillis, clock24h)
    Card(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                MedIcons.icon(dose.med.iconKey),
                contentDescription = MedIcons.label(dose.med.iconKey),
                tint = Color(dose.med.colorArgb.toInt()).takeIf { c -> c.alpha > 0f }
                    ?: MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 10.dp),
            )
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(dose.med.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = listOf(
                    dose.med.strength.takeIf { it.isNotBlank() },
                    dose.med.amount.takeIf { it.isNotBlank() },
                ).filterNotNull().joinToString(" · ").ifBlank { null }
                Row {
                    Text(time, style = MaterialTheme.typography.bodySmall)
                    if (sub != null) {
                        Spacer(Modifier.width(8.dp))
                        Text(sub, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            // Actions live in their own trailing Row (4dp gaps) so Take/Skip/Undo +
            // Edit can never push each other off-screen on ~360dp screens.
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (dose.status) {
                    DoseUiStatus.DUE, DoseUiStatus.MISSED -> {
                        TextButton(
                            onClick = onTake,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Take") }
                        TextButton(
                            onClick = onSkip,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Skip") }
                    }
                    DoseUiStatus.TAKEN, DoseUiStatus.LATE, DoseUiStatus.SKIPPED -> {
                        TextButton(
                            onClick = onUndo,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Undo") }
                        StatusChip(dose.status)
                    }
                    DoseUiStatus.UPCOMING -> StatusChip(dose.status)
                }
                IconButton(onClick = onOpen, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit medication")
                }
            }
        }
    }
}

@Composable
private fun StatusChip(status: DoseUiStatus) {
    val (label, color) = when (status) {
        DoseUiStatus.UPCOMING -> "Upcoming" to MaterialTheme.colorScheme.onSurfaceVariant
        DoseUiStatus.DUE -> "Due" to MaterialTheme.colorScheme.primary
        DoseUiStatus.MISSED -> "Missed" to MaterialTheme.colorScheme.error
        DoseUiStatus.TAKEN -> "Taken" to MaterialTheme.colorScheme.primary
        DoseUiStatus.LATE -> "Late" to MaterialTheme.colorScheme.error
        DoseUiStatus.SKIPPED -> "Skipped" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    // Non-interactive badge: no ripple, no click handling, doesn't announce as a button.
    StatusBadge(label, color)
}
