package com.hefner.pillo.ui.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.DayAdherence
import com.hefner.pillo.domain.UxDecision
import com.hefner.pillo.ui.components.AddRow
import com.hefner.pillo.ui.components.HeroEmptyState
import com.hefner.pillo.ui.components.PanelRow
import com.hefner.pillo.ui.components.RowGroupPanel
import com.hefner.pillo.ui.components.SkeletonPanel
import com.hefner.pillo.ui.components.panelRow
import com.hefner.pillo.ui.theme.pilloBrand
import com.hefner.pillo.ui.theme.heatStep
import com.hefner.pillo.ui.theme.pilloGroupGap
import com.hefner.pillo.ui.components.SectionEyebrow
import com.hefner.pillo.ui.components.SectionHeader
import com.hefner.pillo.ui.components.StatCard
import com.hefner.pillo.ui.util.StatusBadge
import com.hefner.pillo.ui.util.StatusVariant
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * The day's log, with a destination. Before ux37 the rows stopped being interactive
 * the moment they rendered, so "what exactly happened, and what can I fix?" had no
 * in-app answer, and a past dose could not be recorded honestly anywhere (the
 * calendar deliberately blocks backfill, so the log was write-only-from-now-on).
 * Three things change the screen's shape, all inside the review's scope and none of
 * them new architecture:
 *  - each row opens a `log/{logId}` detail sheet (play-04's "View details"). Undo
 *    stays behind today's gate, so the destination is a read layer, not a write path;
 *  - one explicit, labelled "Add past dose" entry, so honesty lives in the log
 *    rather than being forced through the adherence-blocking calendar surface;
 *  - a share action in the top bar exporting the log the user is currently looking
 *    at (Settings' CSV export is three levels away for the task the log invites).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(viewModel: HistoryViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // ux24 Y1: pinned scroll — the medium bar collapses but can never float detached.
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())

    // ux30 E2a: Undo only makes sense while today's schedule is still fresh —
    // gate the inline button to rows whose day label is today's.
    val todayLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, MMM d"))

    // ux37 issue 6: the log's destination. One row of UI state and one suspend
    // lookup — no new nav route, because the data is exactly one log row wide.
    var detailRow by remember { mutableStateOf<LogRow?>(null) }
    var detail by remember { mutableStateOf<LogDetail?>(null) }
    var showPastDose by remember { mutableStateOf(false) }

    LaunchedEffect(detailRow?.log?.id) {
        val row = detailRow
        detail = row?.let { viewModel.detail(it) }
    }

    // Snackbar feedback for undo (feedback only; Undo action stays inline per row).
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        viewModel.snack.collect { event ->
            snackbarHostState.showSnackbar(
                message = event.message,
                duration = SnackbarDuration.Short,
            )
        }
    }

    // ux37 issue 6 (vs play-04's Record header): the log is shareable. One source of
    // truth for the CSV shape — the same SettingsViewModel export the Data section
    // owns — aimed at a cache file, so there is no second export format and no
    // storage permission. The title names the window the user is looking at.
    fun shareLog() {
        scope.launch {
            val msg = runCatching {
                viewModel.shareCsv(context)
            }.getOrElse { "Sharing needs the log export to be available on this device" }
            if (msg != null) {
                snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            }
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
                            // ux43 issue 2: the caption states the same window the
                            // stream reads (UxDecision.LOG_WINDOW_DAYS), so the claim
                            // and the query cannot disagree about coverage.
                            "${state.rows.size} doses · last ${UxDecision.LOG_WINDOW_DAYS} days",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                // ux37 issue 6 (vs play-04): the log's portability lives here, not
                // three levels down under Settings.
                actions = {
                    IconButton(onClick = { shareLog() }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Default.Share, contentDescription = "Share log")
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
            // ux43 issue 5 (vs play-03): the list carries a testTag so the instrumented
            // layer can address the row set by name. Compose 1.7.6 has Modifier.testTag
            // but no testTagsAsResourceId (that is the newer platform accessor the fix
            // field named), so the honest seam is testTag — onNodeWithTag resolves it.
            modifier = Modifier
                .testTag("history-list")
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(pilloGroupGap()),
        ) {
            item {
                // ux26 A1: shared StatCard (identical to Home's summary card).
                StatCard(
                    percent = state.percent,
                    streak = state.streak,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // ux45 (vs play-04): the adherence heat-map strip — the reference's
            // record screen reads the month as color before any list. One cell per
            // day of the SAME window the streak/percent read (heatDays), brand
            // heat rungs via heatStep, no second adherence source.
            if (state.heatDays.isNotEmpty()) {
                // ux61 (expert critics): 30 identical squares on a truly empty
                // log read as a loading skeleton — the empty-hero carries the
                // moment; the strip appears with the first datum.
                if (state.rows.isNotEmpty()) {
                    item(key = "history-heat") { HeatStrip(days = state.heatDays) }
                }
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
                            "As needed" to StatusFilter.PRN,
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
            // ux38 issue 1 (vs play-04): the load window is drawn, not explained.
            if (state.loading && state.rows.isEmpty()) {
                item(key = "history-skeleton") { SkeletonPanel() }
            }
            // ux38 issue 1 (3): `!state.loading` makes this branch a CONFIRMED-empty
            // statement, so its CTA only ever invites an action against a fact.
            if (state.rows.isEmpty() && !state.loading) {
                // ux36 issue 5 + ux37 issue 6: the poster's CTA is the action that
                // exists. Filters hide the rows -> clear them; nothing logged yet ->
                // the honest past entry, which is exactly what this surface is for.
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
                            // ux38 issue 3 (2): with the AddRow above always present,
                            // the hero's job is the one thing the list cannot do:
                            // restore the rows it hid.
                            // ux38 issue 3 (2): filters hid rows -> clear them; an
                            // empty log -> the honest past entry, which is what this
                            // surface is for. (ux37's branch did the inverse: the
                            // affordance appeared exactly when filtering had hidden it.)
                            ctaLabel = if (filtersOn) "Clear filters" else "Add past dose",
                            onCta = if (filtersOn) {
                                {
                                    viewModel.setMedFilter(null)
                                    viewModel.setStatusFilter(null)
                                }
                            } else {
                                { showPastDose = true }
                            },
                        )
                    }
                }
            }
            // ux33 F7 / ux36 issue 3: the day groups own the shared SectionHeader.
            state.rows.map { it.dayLabel }.distinct().forEach { dayLabel ->
                val dayCount = state.rows.count { it.dayLabel == dayLabel }
                // ux38 issue 3 (4): the header now names the kind of day it is, so a
                // day whose coverage came from a back-fill cannot read as a normal
                // full day when scrolled past.
                val backfilledCount = state.rows.count {
                    it.dayLabel == dayLabel && it.log.manual &&
                        // ux46: same-day late takes are Late, not back-dated
                        !UxDecision.isSameDayLate(
                            it.log.scheduledAt, it.log.actionAt, ZoneId.systemDefault(),
                        )
                }
                item(key = "hdr-day-$dayLabel") {
                    SectionHeader(
                        text = dayLabel,
                        value = if (backfilledCount > 0)
                            "$dayCount doses · $backfilledCount back-dated"
                        else "$dayCount doses",
                        emphasisValue = dayLabel == todayLabel,
                    )
                }
            }

            // ux37 issue 6 (vs play-04): the honest past entry leads the panels, so
            // it can never scroll under a day header. It only appears once there is
            // a log to back-fill INTO and at least one active med to attribute to.
            // ux38 issue 3 (2) (vs play-04): ux37's rule was backwards. "There are no
            // rows yet" was the ONE case the entry hid behind — the first-run user was
            // never offered the honest past entry at all — while a filtered-away view
            // of a populated log silently deleted the button. The entry belongs to
            // both: any time there is an active med to attribute a dose to, the row
            // is offered; the hero's CTA is reserved for what it can actually do.
            // ux61 (expert critics, runs/ux61): primary+secondary both flagged the
            // doubled 'Add past dose' — hero CTA AND list row on the empty state.
            // The row only adds information when the hero's CTA is busy with
            // filters, or when there are rows to sit among.
            if (state.pastMedOptions.isNotEmpty() &&
                (
                    state.rows.isNotEmpty() ||
                        state.filterMedId != null || state.filterStatus != null
                    )
            ) {
                item(key = "add-past-dose") {
                    AddRow("Add past dose", onClick = { showPastDose = true })
                }
            }

            // ux37 issue 0 (vs play-04/07): each day group is ONE panel of
            // hairline-divided rows, not one 20dp island per log. Row anatomy
            // (stripe, weight(1f) column, 132dp action slot, StatusBadge) is
            // unchanged — the panel owns the radius now.
            // ux37 issue 6 (vs play-04's 'View details'): the whole row navigates to
            // the detail sheet, so "what happened / what can I fix?" is answerable.
            state.rows.map { it.dayLabel }.distinct().forEach { dayLabel ->
                val dayRows = state.rows.filter { it.dayLabel == dayLabel }
                item(key = "panel-day-$dayLabel") {
                    RowGroupPanel(
                        rows = dayRows.map { row ->
                            // ux38 issue 0: History is the reference ux37 shipped, so
                            // its rows keep their own whole-row click target and stay
                            // plain content in the panel (the row already IS the
                            // destination; adding the panel's chevron wrapper here
                            // would double the affordance ux37 already made honest).
                            panelRow(Modifier.animateItem()) {
                                HistoryRowContent(
                                    row = row,
                                    todayLabel = todayLabel,
                                    onOpen = { detailRow = row },
                                    onUndo = { viewModel.undo(row.log) },
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    // ux37 issue 6: the log/{logId} destination, as a modal sheet. Deliberately not
    // a nav route: the graph has no sheet host, the payload is one log row, and the
    // row's own Undo gate must keep working.
    detailRow?.let { row ->
        ModalBottomSheet(onDismissRequest = { detailRow = null }) {
            LogDetailSheet(
                row = row,
                detail = detail,
                todayLabel = todayLabel,
                onUndo = {
                    viewModel.undo(row.log)
                    detailRow = null
                },
                onDismiss = { detailRow = null },
            )
        }
    }

    if (showPastDose) {
        PastDoseSheet(
            state = state,
            onDismiss = { showPastDose = false },
            onSubmit = { medId, day, time ->
                viewModel.addPastDose(medId, day, time)
                showPastDose = false
            },
        )
    }
}

/**
 * A log row — now a destination. Anatomy is unchanged from ux27 B3 (4dp status
 * stripe, weight(1f) text column, 132dp-min action slot so Undo+badge can never
 * squeeze the name on ~360dp screens); only the panel around it and the click
 * target changed. Undo stays the row's ONE inline action and stays gated to today.
 */
@Composable
private fun HistoryRowContent(
    row: LogRow,
    todayLabel: String,
    onOpen: () -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (label, color) = when (row.log.action) {
        // ux37 issue 1: green = "taken". In the dark scheme the taken hue lives on
        // `secondary`, so this matches Home's StatusChip instead of reading whatever
        // `primary` happens to be.
        DoseAction.TAKEN -> "Taken" to (if (pilloBrand().isDark) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.primary)
        DoseAction.SKIPPED -> "Skipped" to MaterialTheme.colorScheme.outline
        DoseAction.SNOOZED -> "Snoozed" to MaterialTheme.colorScheme.tertiary
        DoseAction.EXPIRED -> "Expired" to MaterialTheme.colorScheme.error
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
            .clickable(onClick = onOpen)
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
            // ux37 issue 6: an out-of-band entry that renders exactly like a native
            // row is a dishonest list, so "Back-dated" is stated on the row itself.
            // ux39 issue 2 (1) (vs play-07): stated as a CHIP. CalendarScreen already
            // renders the same fact that way; leaving History to append it as prose
            // meant one fact had two dialects, and the prose one was the line with a
            // floor and no ceiling. The date/time line stays one short string.
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    buildString {
                        append(row.dayLabel).append(" · ").append(row.timeLabel)
                        if (row.log.prn) append(" · as needed")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (row.log.manual &&
                    // ux46: same-day late take badges Late; only cross-day is Back-dated
                    !UxDecision.isSameDayLate(
                        row.log.scheduledAt, row.log.actionAt, ZoneId.systemDefault(),
                    )
                ) {
                    StatusBadge(StatusVariant.BackDated)
                }
            }
        }
        Row(
            modifier = Modifier.widthIn(min = 132.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (row.log.scheduledAt > 0 && row.dayLabel == todayLabel) {
                // ux43 issue 2 (vs play-04): the reach is UxDecision.undoOffered, the
                // same rule the calendar's rows now read. History's dayLabel comparison
                // is the gate's string form (rows carry no LocalDate); the predicate
                // below is the owner both screens assert.
                // (Gate is `rowDay == today`; nothing here offers it wider.)
                TextButton(
                    onClick = onUndo,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Undo") }
            }
            StatusBadge(label, color)
        }
    }
}

/** The `log/{logId}` layer: what happened, scheduled vs actual, and what it cost. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogDetailSheet(
    row: LogRow,
    detail: LogDetail?,
    todayLabel: String,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            row.log.medName,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        val status = when (row.log.action) {
            DoseAction.TAKEN -> "Taken"
            DoseAction.SKIPPED -> "Skipped"
            DoseAction.SNOOZED -> "Snoozed"
            DoseAction.EXPIRED -> "Expired"
        }
        StatusBadge(status, if (row.log.action == DoseAction.TAKEN) {
            if (pilloBrand().isDark) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outline
        })
        SectionHeader("The entry")
        DetailLine("Scheduled", detail?.scheduledLabel ?: "—")
        DetailLine("Logged", detail?.loggedLabel ?: "—")
        // ux38 issue 3 (3) (vs play-04): the detail sheet stated the fact and hid the
        // consequence. Both halves get named here in the same breath, so the log's own
        // destination is the place a back-dose explains itself.
        if (row.log.manual) {
            // ux42 issue 1 (vs play-04): the sheet states the effect AND whether the
            // effect is reversible, in the same breath. play-04's record screen can say
            // "Stock -2 (now 28)"; when the row is a late memory, undo says the bottle
            // stays where it is. Both halves here, no second place to learn it.
            DetailLine(
                "Entered later",
                "Logged ${row.timeLabel} for ${row.dayLabel} — counted as taken, " +
                    "not in the streak. You added this from History after the day " +
                    "passed, so nothing reminded you that day and the streak stays " +
                    "honest. Undoing this removes the entry; the bottle stays as it is.",
            )
        }
        if (row.log.prn) DetailLine("Type", "As-needed (self-logged)")
        if (detail?.stockDelta != null) DetailLine("Stock", detail.stockDelta)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (row.log.scheduledAt > 0 && row.dayLabel == todayLabel) {
                // ux43 issue 2 (vs play-04): the reach is UxDecision.undoOffered, the
                // same rule the calendar's rows now read. History's dayLabel comparison
                // is the gate's string form (rows carry no LocalDate); the predicate
                // below is the owner both screens assert.
                // (Gate is `rowDay == today`; nothing here offers it wider.)
                // The SAME gate as the inline button: Undo is only live while today
                // is fresh. The sheet adds no new write path, by design.
                Button(onClick = onUndo, modifier = Modifier.heightIn(min = 48.dp)) { Text("Undo") }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Close")
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * ux45 (vs play-04): the adherence heat-map strip. One cell per day, oldest on the
 * left; a day's rung is the brand's own `heatStep` mapping (the calendar's, not a
 * new scale), days with nothing scheduled wear the quiet surfaceVariant. Every cell
 * carries its fact as contentDescription so the strip is data, not decoration.
 */
@Composable
private fun HeatStrip(days: List<DayAdherence>, modifier: Modifier = Modifier) {
    val brand = pilloBrand()
    val emptyCell = MaterialTheme.colorScheme.surfaceVariant
    val ordered = remember(days) { days.sortedBy { it.date } }
    val dayFmt = DateTimeFormatter.ofPattern("EEE, MMM d")
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ordered.forEach { day ->
                val alpha = heatStep(day.taken, day.scheduled)
                val desc = if (day.scheduled == 0) {
                    "${day.date.format(dayFmt)} · no doses scheduled"
                } else {
                    "${day.date.format(dayFmt)} · ${day.taken} of ${day.scheduled} taken"
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                        .background(
                            if (alpha <= 0f) emptyCell else brand.blue.copy(alpha = alpha),
                            RoundedCornerShape(3.dp),
                        )
                        .semantics { contentDescription = desc },
                )
            }
        }
        Text(
            "Last ${ordered.size} days · darker = fuller day",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** How far back the honest past entry may reach: the same window History shows. */
private val pastDoseWindowDays = 90L

/**
 * The honest past-dose entry — med + day + time, writing ONE back-dated TAKEN row.
 * The calendar keeps blocking past days on purpose; this is the single, explicit,
 * labelled way to do it, the streak never sees the result, and the day can never be
 * out of the window History can account for.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PastDoseSheet(
    state: HistoryState,
    onDismiss: () -> Unit,
    onSubmit: (Long, LocalDate, LocalTime) -> Unit,
) {
    var medId by remember { mutableStateOf(state.pastMedOptions.firstOrNull()?.id) }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val windowStart = remember(today) { today.minusDays(pastDoseWindowDays - 1) }
    var day by remember { mutableStateOf(today.minusDays(1)) }
    val timeState = rememberTimePickerState(is24Hour = state.clock24h)
    val futureDay = day.isAfter(today)
    val tooOld = day.isBefore(windowStart)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Add past dose",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "For a dose you already took. It lands in History as back-dated and " +
                    "never inflates your streak.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SectionHeader("Medication")
            // Radio rows: this is a single-select choice, and the picker has to read
            // as a choice even when only one med is active.
            state.pastMedOptions.forEach { opt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { medId = opt.id },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RadioButton(selected = opt.id == medId, onClick = { medId = opt.id })
                    Text(opt.name, modifier = Modifier.weight(1f))
                    if (opt.tracked) {
                        Text(
                            "Stock ${opt.stockCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            SectionHeader("Day")
            // Steppers rather than a raw text field: a day typed wrong is a silent
            // lie in the log, and a bounded stepper cannot lie.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { if (day.isAfter(windowStart)) day = day.minusDays(1) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Earlier") }
                Text(
                    day.format(DateTimeFormatter.ofPattern("EEE, MMM d")),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { if (day.isBefore(today)) day = day.plusDays(1) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Later") }
            }
            Text(
                listOfNotNull(
                    "The window History shows (last ${pastDoseWindowDays} days)"
                        .takeIf { true },
                    if (futureDay) "Pick a day that already passed." else null,
                    if (tooOld) "That day is older than the log window." else null,
                ).joinToString(" "),
                style = MaterialTheme.typography.bodySmall,
                color = if (futureDay || tooOld) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionHeader("Time")
            TimePicker(state = timeState)

            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = medId != null && !futureDay && !tooOld,
                    onClick = {
                        medId?.let {
                            onSubmit(it, day, LocalTime.of(timeState.hour, timeState.minute))
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Log dose") }
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        }
    }
}
