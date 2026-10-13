package com.hefner.pillo.ui.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hefner.pillo.ui.components.HeroEmptyState
import com.hefner.pillo.ui.components.SectionEyebrow
import com.hefner.pillo.ui.components.SectionHeader
import com.hefner.pillo.ui.components.StatCard
import com.hefner.pillo.ui.util.StatusBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(viewModel: HistoryViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // ux24 Y1: pinned scroll — the medium bar collapses but can never float detached.
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())

    // ux30 E2a: Undo only makes sense while today's schedule is still fresh —
    // gate the inline button to rows whose day label is today's.
    val todayLabel = java.time.LocalDate.now()
        .format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))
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
                // ux26 A1: shared StatCard (identical to Home's summary card —
                // same labels, count-up values, and streak>=7 primaryContainer tint).
                StatCard(
                    percent = state.percent,
                    streak = state.streak,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // Med filter chips (All + every med present in history)
            if (state.medOptions.isNotEmpty()) {
                item {
                    SectionEyebrow("Filter by medication")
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
                    SectionEyebrow("Filter by status")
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
                // ux36 issue 5 (vs play-01/05/08): History was the last tab whose
                // empty state apologised — 40sp emoji + a caption — while Home,
                // Calendar and Meds all got the ux34 H2 poster. Same treatment now,
                // and the CTA goes back to the filter state the old caption merely
                // *mentioned* ("check your filters"): if any filter is on, clear it.
                // ux35 F4's scaleIn entrance (280ms) keeps the cadence identical to
                // Home's hero so the four heroes arrive the same way.
                item(key = "history-empty-hero") {
                    var heroVisible by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { heroVisible = true }
                    val filtersOn = state.filterMedId != null || state.filterStatus != null
                    AnimatedVisibility(
                        visible = heroVisible,
                        enter = scaleIn(initialScale = 0.94f, animationSpec = tween(280)),
                    ) {
                        HeroEmptyState(
                            emoji = "📜",
                            headline = "Nothing logged yet",
                            sub = if (filtersOn)
                                "No doses match the filters you have set"
                            else
                                "Doses you take land here, day by day",
                            emphasisWord = "logged",
                            ctaLabel = if (filtersOn) "Clear filters" else null,
                            onCta = if (filtersOn) {
                                {
                                    viewModel.setMedFilter(null)
                                    viewModel.setStatusFilter(null)
                                }
                            } else null,
                        )
                    }
                }
            }
            // ux33 F7: History was a flat wall — each day gets a group header
            // counting that day's doses. ux36 issue 3 hoists those headers OUT of
            // the row loop and onto the shared SectionHeader, so a History day
            // group is one glyph with the Meds buckets and Home's day buckets
            // (the old inline Text was the bare titleSmall dialect with no
            // hairline; grep showed History had zero HorizontalDivider imports).
            state.rows.map { it.dayLabel }.distinct().forEach { dayLabel ->
                val dayCount = state.rows.count { it.dayLabel == dayLabel }
                item(key = "hdr-day-$dayLabel") {
                    SectionHeader(
                        text = dayLabel,
                        value = "$dayCount doses",
                        emphasisValue = dayLabel == todayLabel,
                    )
                }
            }
            itemsIndexed(state.rows, key = { _, row -> row.log.id }) { index, row ->
                // ux21 V3b/c: distinct status hues (Snoozed=tertiary, Skipped=outline,
                // Expired=error) + a 4dp leading stripe in the status colour, so rows
                // read as triage cards instead of flat white cards.
                val (label, color) = when (row.log.action) {
                    com.hefner.pillo.domain.DoseAction.TAKEN -> "Taken" to MaterialTheme.colorScheme.primary
                    com.hefner.pillo.domain.DoseAction.SKIPPED -> "Skipped" to MaterialTheme.colorScheme.outline
                    com.hefner.pillo.domain.DoseAction.SNOOZED -> "Snoozed" to MaterialTheme.colorScheme.tertiary
                    com.hefner.pillo.domain.DoseAction.EXPIRED -> "Expired" to MaterialTheme.colorScheme.error
                }
                // ux27 B3: mirror Home's DoseRow — stripe + weight(1f) text column
                // (name/sub-line maxLines=1 + Ellipsis) + a fixed 132dp-min action
                // slot so Undo+badge can never squeeze the name on ~360dp screens.
                Card(modifier = Modifier.fillMaxWidth().animateItem()) {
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
                            Text(
                                row.log.medName,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${row.dayLabel} · ${row.timeLabel}" + if (row.log.prn) " · PRN" else "",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            modifier = Modifier.widthIn(min = 132.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (row.log.scheduledAt > 0 && row.dayLabel == todayLabel) {
                                TextButton(
                                    onClick = { viewModel.undo(row.log) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text("Undo") }
                            }
                            StatusBadge(label, color)
                        }
                    }
                }
            }
        }
    }
}
