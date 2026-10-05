package com.hefner.pillo.ui.meds

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hefner.pillo.ui.components.MedIconChip
import com.hefner.pillo.ui.util.StatusBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedsScreen(
    onEditMed: (Long) -> Unit,
    viewModel: MedsViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<MedRow?>(null) }
    // ux24 Y4: pinned scroll bar, matching the other scrollable screens.
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())
    // ux31 F4: find-one-med search. Filters Active + Archived by name/strength/
    // amount; the section headers recompute over the filtered subset.
    var search by rememberSaveable { mutableStateOf("") }
    val query = search.trim()
    val visibleRows = state.rows.filter { row ->
        query.isEmpty() ||
            row.med.name.contains(query, ignoreCase = true) ||
            row.med.strength.contains(query, ignoreCase = true) ||
            row.med.amount.contains(query, ignoreCase = true)
    }

    // Snackbar feedback after delete (feedback only, no undo this iteration).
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
            Column {
                TopAppBar(
                    title = { Text("Medications") },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
                // ux31 F4: pinned search row under the app bar (30+ med lists).
                if (state.rows.isNotEmpty()) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search medications") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (search.isNotEmpty()) {
                                IconButton(onClick = { search = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    )
                }
            }
        },
        // ux25 Z2b: FAB mirrors Home's add affordance (0L = new med).
        floatingActionButton = {
            FloatingActionButton(onClick = { onEditMed(0L) }) {
                Icon(Icons.Filled.Add, contentDescription = "Add medication")
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.rows.isEmpty() && !state.loading) {
                // ux25 Z2a: empty state matches the Home/Calendar emoji pattern
                // and gives the promoted tab a working add affordance.
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    ) {
                        Text("💊", fontSize = 40.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "No medications yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Add your first med to get started",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { onEditMed(0L) }) {
                            Text("Add medication")
                        }
                    }
                }
            }
            // ux25 Z3d: Active/Archived section headers (rows arrive active-first).
            // ux31 F4: sections recompute over the search-filtered subset; a query
            // that hides everything gets an honest empty state.
            if (query.isNotEmpty() && visibleRows.isEmpty()) {
                item(key = "no-matches") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                    ) {
                        Text("🔍", fontSize = 40.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "No matches for \"$query\"",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Clear the search to see all medications.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            val activeRows = visibleRows.filter { it.med.active }
            val archivedRows = visibleRows.filter { !it.med.active }
            if (activeRows.isNotEmpty()) {
                item(key = "hdr-active") { SectionHeader("Active") }
                items(activeRows, key = { "active-${it.med.id}" }) { row ->
                    MedRowCard(row = row, onEditMed = onEditMed, onDelete = { pendingDelete = row })
                }
            }
            if (archivedRows.isNotEmpty()) {
                item(key = "hdr-archived") { SectionHeader("Archived") }
                items(archivedRows, key = { "archived-${it.med.id}" }) { row ->
                    MedRowCard(row = row, onEditMed = onEditMed, onDelete = { pendingDelete = row })
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }

        val pending = pendingDelete
        if (pending != null) {
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("Delete ${pending.med.name}?") },
                text = { Text("Its schedule and dose history will be removed.") },
                confirmButton = {
                    TextButton(onClick = {
                        pendingDelete = null
                        viewModel.delete(pending.med.id) {}
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
                },
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/**
 * ux25 Z3: med rows now match the Home DoseRow rhythm — 10dp icon gutter,
 * two-line body (name + condensed strength · amount · schedule), and a fixed
 * 132dp-min trailing action slot so badge/Edit/Delete can't squeeze the name.
 */
@Composable
private fun MedRowCard(
    row: MedRow,
    onEditMed: (Long) -> Unit,
    onDelete: () -> Unit,
) {
    val med = row.med
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEditMed(med.id) },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MedIconChip(med.iconKey, med.colorArgb)
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(med.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(med.strength, med.amount, row.scheduleSummary)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                    .let { s ->
                        if (med.stockTrackingEnabled) "$s · Stock ${med.stockCount}" else s
                    }
                if (sub.isNotBlank()) {
                    Text(
                        sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // Trailing actions live in one fixed-min-width slot (like DoseActionsBlock)
            // so the badge + icon buttons never push each other off-screen.
            Row(
                modifier = Modifier.widthIn(min = 132.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusBadge(
                    if (med.active) "Active" else "Archived",
                    if (med.active) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(onClick = { onEditMed(med.id) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit medication")
                }
                // ux25 Z4: Filled Delete for weight consistency with the nav bar icons.
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete ${med.name}", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
