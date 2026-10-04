package com.hefner.pillo.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hefner.pillo.ui.util.StatusBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(viewModel: HistoryViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Snackbar feedback for undo (feedback only; Undo action stays inline per row).
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snack.collect { event ->
            snackbarHostState.showSnackbar(
                message = event.message,
                duration = SnackbarDuration.Short,
            )
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { TopAppBar(title = { Text("History") }) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Card(modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("Current streak", style = MaterialTheme.typography.labelMedium)
                            Text("${state.streak} days", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    Card(modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("30-day adherence", style = MaterialTheme.typography.labelMedium)
                            Text("${state.percent}%", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (state.rows.isEmpty() && !state.loading) {
                item { Text("No dose history yet.", modifier = Modifier.padding(vertical = 24.dp)) }
            }
            items(state.rows, key = { it.log.id }) { row ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.log.medName, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${row.dayLabel} · ${row.timeLabel}" + if (row.log.prn) " · PRN" else "",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        val (label, color) = when (row.log.action) {
                            com.hefner.pillo.domain.DoseAction.TAKEN -> "Taken" to MaterialTheme.colorScheme.primary
                            com.hefner.pillo.domain.DoseAction.SKIPPED -> "Skipped" to MaterialTheme.colorScheme.onSurfaceVariant
                            com.hefner.pillo.domain.DoseAction.SNOOZED -> "Snoozed" to MaterialTheme.colorScheme.onSurfaceVariant
                            com.hefner.pillo.domain.DoseAction.EXPIRED -> "Expired" to MaterialTheme.colorScheme.error
                        }
                        if (!row.log.prn && row.log.scheduledAt > 0) {
                            TextButton(onClick = { viewModel.undo(row.log) }) { Text("Undo") }
                        }
                        StatusBadge(label, color)
                    }
                }
            }
        }
    }
}
