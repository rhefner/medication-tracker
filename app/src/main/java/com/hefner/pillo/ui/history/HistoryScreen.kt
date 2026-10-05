package com.hefner.pillo.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hefner.pillo.ui.util.StatusBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(viewModel: HistoryViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // ux24 Y1: pinned scroll — the medium bar collapses but can never float detached.
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())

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
        topBar = {
            // ux24 Y1: medium bar with contextual subtitle, pinned (never floats detached).
            MediumTopAppBar(
                title = {
                    Column {
                        Text("History")
                        Text(
                            "${state.rows.size} doses · last 90 days",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // ux24 Y3: flame + count-up streak, card tints primaryContainer at 7d+.
                    val shownStreak by animateIntAsState(
                        targetValue = state.streak,
                        animationSpec = tween(600),
                        label = "historyStreak",
                    )
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(
                            containerColor = if (state.streak >= 7) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                        ),
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text("Current streak", style = MaterialTheme.typography.labelMedium)
                            Text(
                                "🔥 $shownStreak days",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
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
            // Med filter chips (All + every med present in history)
            if (state.medOptions.isNotEmpty()) {
                item {
                    Text("Filter by medication", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = state.filterMedId == null,
                            onClick = { viewModel.setMedFilter(null) },
                            label = { Text("All") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        state.medOptions.forEach { (id, name) ->
                            FilterChip(
                                selected = state.filterMedId == id,
                                onClick = { viewModel.setMedFilter(if (state.filterMedId == id) null else id) },
                                label = { Text(name) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }
                // Status filter chips
                item {
                    Text("Filter by status", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = state.filterStatus == null,
                            onClick = { viewModel.setStatusFilter(null) },
                            label = { Text("All") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        listOf(
                            "Taken" to StatusFilter.TAKEN,
                            "Skipped" to StatusFilter.SKIPPED,
                            "Snoozed" to StatusFilter.SNOOZED,
                            "Expired" to StatusFilter.EXPIRED,
                            "PRN" to StatusFilter.PRN,
                        ).forEach { (label, filter) ->
                            FilterChip(
                                selected = state.filterStatus == filter,
                                onClick = { viewModel.setStatusFilter(if (state.filterStatus == filter) null else filter) },
                                label = { Text(label) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }
            }
            if (state.rows.isEmpty() && !state.loading) {
                // Pizzazz (ux20 T6): friendly empty state (filters may also hide all rows).
                item {
                    Column(
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    ) {
                        Text("📜", fontSize = 40.sp)
                        Text(
                            "Nothing here yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Logged doses will appear here (check your filters)",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            items(state.rows, key = { it.log.id }) { row ->
                // ux21 V3b/c: distinct status hues (Snoozed=tertiary, Skipped=outline,
                // Expired=error) + a 4dp leading stripe in the status colour, so rows
                // read as triage cards instead of flat white cards.
                val (label, color) = when (row.log.action) {
                    com.hefner.pillo.domain.DoseAction.TAKEN -> "Taken" to MaterialTheme.colorScheme.primary
                    com.hefner.pillo.domain.DoseAction.SKIPPED -> "Skipped" to MaterialTheme.colorScheme.outline
                    com.hefner.pillo.domain.DoseAction.SNOOZED -> "Snoozed" to MaterialTheme.colorScheme.tertiary
                    com.hefner.pillo.domain.DoseAction.EXPIRED -> "Expired" to MaterialTheme.colorScheme.error
                }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .height(IntrinsicSize.Max)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(4.dp)
                                .background(color),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.log.medName, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${row.dayLabel} · ${row.timeLabel}" + if (row.log.prn) " · PRN" else "",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (row.log.scheduledAt > 0) {
                            TextButton(onClick = { viewModel.undo(row.log) }) { Text("Undo") }
                        }
                        StatusBadge(label, color)
                    }
                }
            }
        }
    }
}
