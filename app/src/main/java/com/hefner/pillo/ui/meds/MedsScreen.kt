package com.hefner.pillo.ui.meds

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedButton
import com.hefner.pillo.ui.components.HeroEmptyState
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.HorizontalDivider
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
import com.hefner.pillo.domain.ScheduleType
import com.hefner.pillo.ui.home.rememberMotionReduced
import com.hefner.pillo.ui.components.MedIconChip
import com.hefner.pillo.ui.util.StatusBadge

/**
 * ux35 F3 (vs play-06 "My Trackers"): the active list groups by scheduleType —
 * "Every day" / "On specific days" / "Every N days" / "As needed" — with an
 * eyebrow+hairline header per bucket (the ux34 SectionCard title treatment),
 * instead of one undifferentiated 'Active' dump. Archived keeps a single fold.
 *
 * ux35 F3 also drops the ux25 FAB: the wide '+ Add medication' outlined action
 * (ux34 M4, first list item) is the single add affordance, exactly like
 * play-06's '+ Add Trackers'.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedsScreen(
    onEditMed: (Long) -> Unit,
    viewModel: MedsViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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
        // ux35 F3 (vs play-06): no FAB — the wide '+ Add medication' outlined
        // action below is the single add affordance; two was redundant.
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ux34 M4 (vs play-06 tracker card): the add affordance is a wide
            // outlined action as the FIRST item, not just the FAB.
            if (!state.loading) {
                item(key = "add-medication") {
                    OutlinedButton(
                        onClick = { onEditMed(0L) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Add medication")
                    }
                }
            }
            if (state.rows.isEmpty() && !state.loading) {
                // ux34 H2 (vs play-01/05/08): hero card with CTA, not a caption.
                item(key = "empty-hero") {
                    // ux34 H2 (vs play-01/05/08): hero card with CTA, not a caption.
                    HeroEmptyState(
                        emoji = "💊",
                        headline = "Your meds live here",
                        sub = "Add one and Pillo will remind you until it's taken",
                        emphasisWord = "meds",
                        ctaLabel = "Add medication",
                        onCta = { onEditMed(0L) },
                    )
                }
            }
            // ux35 F3: schedule-grouped active buckets (play-06 tracker list) +
            // one Archived fold. ux31 F4 keeps the search contract: a query that
            // hides everything still gets an honest empty state.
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
                // ux35 F3: empty scheduleType rows can't vanish — bucket them
                // under Daily so nothing silently disappears from the list.
                val bySchedule: List<Pair<String, List<MedRow>>> = listOf(
                    "Every day" to activeRows.filter { it.med.schedule.type == ScheduleType.DAILY },
                    "On specific days" to activeRows.filter { it.med.schedule.type == ScheduleType.WEEKLY },
                    "Every N days" to activeRows.filter { it.med.schedule.type == ScheduleType.INTERVAL },
                    "As needed" to activeRows.filter { it.med.schedule.type == ScheduleType.PRN },
                ).map { (label, rows) ->
                    if (rows.isEmpty()) {
                        "Every day" to activeRows.filter { it.med.schedule.type == ScheduleType.DAILY }
                    } else label to rows
                }.filter { (_, rows) -> rows.isNotEmpty() }
                // Merge any stray-type rows into the "Every day" bucket so the
                // sum of the bucket rows always equals activeRows.size.
                val strays = activeRows.filter { row ->
                    bySchedule.none { (_, rows) -> rows.any { it.med.id == row.med.id } }
                }
                val buckets = if (strays.isEmpty()) bySchedule else {
                    val merged = bySchedule.toMutableList()
                    val dailyIdx = merged.indexOfFirst { it.first == "Every day" }
                    if (dailyIdx >= 0) merged[dailyIdx] = "Every day" to merged[dailyIdx].second + strays
                    else merged.add(0, "Every day" to strays)
                    merged
                }
                buckets.forEach { (label, rows) ->
                    item(key = "hdr-${label.hashCode()}") {
                        SectionHeader("$label · ${rows.size}")
                    }
                    items(rows, key = { "active-${it.med.id}" }) { row ->
                        MedRowCard(row = row, modifier = Modifier.animateItem(), onEditMed = onEditMed)
                    }
                }
            }
            if (archivedRows.isNotEmpty()) {
                item(key = "hdr-archived") {
                    SectionHeader("Archived · ${archivedRows.size}")
                }
                items(archivedRows, key = { "archived-${it.med.id}" }) { row ->
                    MedRowCard(row = row, modifier = Modifier.animateItem(), onEditMed = onEditMed)
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

/**
 * ux35 F3: eyebrow-style list header reusing the ux34 SectionCard title
 * treatment — uppercase letterSpacing labelLarge in the (now royal-blue)
 * primary + a hairline, instead of the old bare titleSmall primary text.
 */
@Composable
private fun SectionHeader(text: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.primary,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/**
 * ux25 Z3: med rows now match the Home DoseRow rhythm — 10dp icon gutter,
 * two-line body (name + condensed strength · amount · schedule), and a fixed
 * 132dp-min trailing action slot so badge/Edit/Delete can't squeeze the name.
 * ux34 M4 (vs play-06): the whole row navigates; trailing is one status chip +
 * a 20dp chevron, and Delete (and the redundant Edit button) live on the editor.
 */
@Composable
private fun MedRowCard(
    row: MedRow,
    modifier: Modifier = Modifier,
    onEditMed: (Long) -> Unit,
) {
    val med = row.med
    Card(
        modifier = modifier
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
            // ux34 M4 (vs play-06 tracker card): trailing is one status chip + a 20dp
            // chevron — the whole row navigates to the editor, so Delete (and the
            // redundant Edit button) live on the edit screen, not crammed here.
            Row(
                modifier = Modifier.widthIn(min = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusBadge(
                    if (med.active) "Active" else "Archived",
                    if (med.active) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
