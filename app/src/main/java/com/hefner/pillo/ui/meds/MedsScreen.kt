package com.hefner.pillo.ui.meds

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.foundation.layout.heightIn
import com.hefner.pillo.ui.components.HeroEmptyState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import com.hefner.pillo.ui.components.SectionHeader
import com.hefner.pillo.ui.util.StatusBadge

/**
 * ux36 issue 2 (vs play-04/07): the day's meds are ONE rounded panel per schedule
 * bucket, carrying hairline-divided rows, with '+ Add medication' folded into the
 * first bucket as row 0 — play-07's '+ Add Trackers' sits in the list, not above
 * it. Before this it was a floating OutlinedButton, then 20dp-radius row islands
 * stacked 10dp apart, i.e. a settings list rather than the tracker list Pillo is.
 *
 * ux35 F3 (vs play-06) keeps the scheduleType bucketing (Every day / On specific
 * days / Every N days / As needed) with an eyebrow+hairline header per bucket, and
 * keeps the ux25 FAB's removal — the Add row is the single add affordance.
 * Archived stays one fold, now as a panel too.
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
            // ux36 issue 2 (vs play-04/07): Pillo's tracker list is ONE rounded
            // panel carrying hairline-divided rows, and the Add action sits INSIDE
            // it as row 0 (play-07's '+ Add Trackers') — not as a floating button
            // above a stack of 20dp islands. Each schedule bucket gets one group
            // card (eyebrow header above it, rows inside, hairlines between), the
            // Archived fold gets the same treatment, and the search-no-matches
            // branch becomes a hero empty state with a real Clear-search CTA.
            if (!state.loading) {
                if (state.rows.isEmpty()) {
                    // ux34 H2 (vs play-01/05/08): hero card with CTA, not a caption.
                    item(key = "empty-hero") {
                        HeroEmptyState(
                            emoji = "💊",
                            headline = "Your meds live here",
                            sub = "Add one and Pillo will remind you until it's taken",
                            emphasisWord = "meds",
                            ctaLabel = "Add medication",
                            onCta = { onEditMed(0L) },
                        )
                    }
                } else if (query.isNotEmpty() && visibleRows.isEmpty()) {
                    // ux36 issue 2 (vs play-04/07): the search miss is an empty
                    // state, not a caption — and it gets the CTA its own copy asks
                    // for ("clear the search"). ux34 H2 already promoted Home /
                    // Calendar / Meds' main empties; this is the last emoji+caption
                    // block that survived on Meds.
                    item(key = "no-matches") {
                        HeroEmptyState(
                            emoji = "🔍",
                            headline = "No matches",
                            sub = "Nothing here matches \"$query\"",
                            emphasisWord = "matches",
                            ctaLabel = "Clear search",
                            onCta = { search = "" },
                        )
                    }
                } else {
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
                        buckets.forEachIndexed { bi, (label, rows) ->
                            item(key = "hdr-${label.hashCode()}") {
                                // ux36 issue 1 (vs play-07): Meds' one yellow moment —
                                // the bucket's own count (the value half of the label +
                                // value pair the iter35 spec asked for).
                                SectionHeader(
                                    text = label,
                                    value = rows.size.toString(),
                                    emphasisValue = bi == 0,
                                )
                            }
                            // ux36 issue 2: one panel, not n islands. Rows render as
                            // plain content inside one Card, divided by outlineVariant
                            // hairlines; the FIRST group also carries the Add row 0
                            // (play-07), so the list panel owns the add affordance.
                            item(key = "panel-active-${label.hashCode()}") {
                                // ux36 issue 2: one panel, not n islands — the Add
                                // row leads the first bucket (play-07).
                                val addRow: Pair<Modifier, @Composable () -> Unit>? =
                                    if (bi == 0 && query.isEmpty()) {
                                        Modifier.animateItem() to @Composable { AddMedRow { onEditMed(0L) } }
                                    } else {
                                        null
                                    }
                                val panelRows: List<Pair<Modifier, @Composable () -> Unit>> =
                                    listOfNotNull(addRow) + rows.map { row ->
                                        Modifier.animateItem() to
                                            @Composable { MedRowContent(row = row, onEditMed = onEditMed) }
                                    }
                                RowGroupPanel(rows = panelRows)
                            }
                        }
                    }
                    if (archivedRows.isNotEmpty()) {
                        item(key = "hdr-archived") {
                            SectionHeader(
                                text = "Archived",
                                value = archivedRows.size.toString(),
                                emphasisValue = activeRows.isEmpty(),
                            )
                        }
                        item(key = "panel-archived") {
                            RowGroupPanel(
                                rows = archivedRows.map { row ->
                                    Modifier.animateItem() to
                                        @Composable { MedRowContent(row = row, onEditMed = onEditMed) }
                                },
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

/**
 * ux25 Z3: med rows now match the Home DoseRow rhythm — 10dp icon gutter,
 * two-line body (name + condensed strength · amount · schedule), and a fixed
 * trailing action slot so the badge can't squeeze the name.
 * ux34 M4 (vs play-06): the whole row navigates; trailing is one status chip +
 * a 20dp chevron, and Delete (and the redundant Edit button) live on the editor.
 *
 * ux36 issue 2 (vs play-04/07): this is row CONTENT, not a Card. The panel around
 * it owns the radius; Pillo's tracker list is one rounded panel with hairlines
 * between rows, so a Card-per-row would stack 20dp islands and break that voice.
 */
@Composable
private fun MedRowContent(
    row: MedRow,
    modifier: Modifier = Modifier,
    onEditMed: (Long) -> Unit,
) {
    val med = row.med
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onEditMed(med.id) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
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

/**
 * ux36 issue 2 (vs play-04/07): one rounded panel carrying hairline-divided rows.
 * Pillo's tracker lists are never a stack of separate cards — play-07 shows a
 * single off-white panel whose rows are separated by light dividers (and whose
 * '+ Add Trackers' row lives inside it), so every list group now renders through
 * this: a Card on the ladder's 20dp card rung, with the row CONTENT stacked inside
 * and an outlineVariant hairline between adjacent rows (never above the first row
 * or below the last, so the panel edge stays clean).
 *
 * Rows arrive as (modifier, content) pairs rather than a ColumnScope slot because
 * the hairline has to sit BETWEEN them and a slot can't know its own position —
 * this keeps each row's own modifier (animateItem, fillMaxWidth) intact.
 */
@Composable
private fun RowGroupPanel(
    rows: List<Pair<Modifier, @Composable () -> Unit>>,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { index, (rowModifier, rowContent) ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                Box(modifier = rowModifier.fillMaxWidth()) { rowContent() }
            }
        }
    }
}

/**
 * ux36 issue 2 (vs play-07): '+ Add medication' as row 0 INSIDE the first group
 * panel — play-07's '+ Add Trackers' sits in the list, not above it. Replaces the
 * ux34 M4 floating OutlinedButton, which read as a detached button stranded
 * between the search field and the first bucket.
 */
@Composable
private fun AddMedRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            Icons.Default.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            "Add medication",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
