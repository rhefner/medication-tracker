package com.hefner.pillo.ui.calendar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.ui.components.MedIconChip
import com.hefner.pillo.ui.components.RowGroupPanel
import com.hefner.pillo.ui.theme.pilloBrand
import com.hefner.pillo.ui.components.SectionHeader
import com.hefner.pillo.ui.components.HeroEmptyState
import com.hefner.pillo.ui.theme.pilloBrand
import com.hefner.pillo.ui.util.StatusBadge
import com.hefner.pillo.ui.util.TimeFmt
import java.time.DayOfWeek
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(viewModel: CalendarViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // ux24 Y1: pinned medium bar — collapses but never floats detached.
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())
    // ux36 issue 1 (vs play-04): one source for the heat ramp. The ramp itself is
    // unchanged (0 / .15 / .45 / .75 / 1 alpha); only its hue moves off
    // colorScheme.primary onto the brand's royal blue, so adherence looks like
    // adherence in both schemes instead of green-in-dark / blue-in-light.
    val heatBlue = pilloBrand().blue
    // ux37 issue 1 (vs play-04): the SELECTED day is the calendar's selection cue,
    // and must be blue in both schemes. primaryContainer is green in dark, so the
    // wash now rides the brand's legible blue at the same 0.55 alpha.
    val brandSelection = pilloBrand().blueOnSurface.copy(alpha = 0.55f)

    // Snackbar feedback for slot actions (with Undo), mirroring HomeScreen.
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
            // ux24 Y1: medium bar; subtitle is the visible month the screen shows.
            MediumTopAppBar(
                title = {
                    Column {
                        Text("Schedule")
                        Text(
                            state.month.format(monthFmt),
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ux33 F3 (vs play-04): one rounded Card wraps the month header,
            // weekday rail, day grid and the heat legend. Heat now renders as a
            // day-sized (28dp) filled circle BEHIND the numeral with a 4-step
            // alpha ramp, so the adherence signal survives a glance.
            item(key = "calendar-card") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        // Month header — ux27 B2c: 'Today' chip jumps back to the
                        // current month; ux27 B2d: nextMonth is future-bound (VM).
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(onClick = { viewModel.prevMonth() }) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                            }
                            Text(
                                state.month.format(monthFmt),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (state.month != YearMonth.from(state.today)) {
                                AssistChip(
                                    onClick = { viewModel.goToday() },
                                    label = { Text("Today") },
                                )
                            }
                            IconButton(onClick = { viewModel.nextMonth() }) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                            }
                        }
                        // Weekday labels (Sunday-start, full names at 10sp).
                        Row(modifier = Modifier.fillMaxWidth()) {
                            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { label ->
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    Text(
                                        label,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        // Day grid — the whole weight(1f)xaspectRatio cell is the tap
                        // target (48dp floor). Heat circle sits behind the numeral;
                        // selected/today keep their container-circle cue *around* it.
                        val rows = (state.leadingBlanks + state.days.size + 6) / 7
                        (0 until rows).forEach { row ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                (0 until 7).forEach { col ->
                                    val idx = row * 7 + col - state.leadingBlanks
                                    val day = if (idx in state.days.indices) state.days[idx] else null
                                    val isToday = day?.date == state.today
                                    // 4-step ramp over taken/total: empty -> .15,
                                    // <=50% -> .45, <100% -> .75, 100% -> 1f.
                                    val ratio = if (day != null && day.total > 0) {
                                        day.taken.toFloat() / day.total
                                    } else 0f
                                    val heatAlpha = when {
                                        day == null || day.total == 0 -> 0f
                                        ratio >= 1f -> 1f
                                        ratio > 0.99f -> 0.75f
                                        ratio >= 0.5f -> 0.45f
                                        else -> 0.15f
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .heightIn(min = 48.dp)
                                            .then(
                                                if (day != null) {
                                                    Modifier.clickable { viewModel.select(day.date) }
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (day != null) {
                                            // Selection/today ring: a stroked ring
                                            // rather than a fill, so the heat circle
                                            // behind the numeral stays readable.
                                            // ux37 issue 1 (vs play-04): blue means "you
                                            // are here" (selected day) and blue means
                                            // "today" — the day circles used to take
                                            // primaryContainer (green in dark) and
                                            // secondaryContainer, so on a dark-OS
                                            // device today and the selection were
                                            // green under a blue heat map. Dark now
                                            // ships a blue secondaryContainer, and
                                            // the selection ring uses the brand's
                                            // legible blue directly.
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .background(
                                                        when {
                                                            day.date == state.selected ->
                                                                brandSelection
                                                            isToday ->
                                                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                                            else -> Color.Transparent
                                                        },
                                                        CircleShape,
                                                    )
                                                    .padding(4.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                // Heat circle behind the numeral.
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .background(
                                                            // ux36 issue 1 (vs play-04):
                                                            // adherence heat is brand
                                                            // blue in BOTH schemes —
                                                            // the dark scheme's primary
                                                            // is the green "taken" hue,
                                                            // so heat read as status,
                                                            // not adherence. pilloBrand()
                                                            // .blue is royal blue
                                                            // everywhere.
                                                            if (heatAlpha > 0f) {
                                                                heatBlue.copy(alpha = heatAlpha)
                                                            } else {
                                                                Color.Transparent
                                                            },
                                                            CircleShape,
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        day.date.dayOfMonth.toString(),
                                                        fontSize = 13.sp,
                                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (heatAlpha >= 0.75f) {
                                                            Color.White
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurface
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        // 4-swatch heat legend (play-04): swatch alpha matches the ramp.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf("0%" to 0.15f, "50%" to 0.45f, "99%" to 0.75f, "100%" to 1f)
                                .forEach { (label, alpha) ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(heatBlue.copy(alpha = alpha), CircleShape),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                        }
                    }
                }
            }

            // Selected day slots
            val sel = state.selected
            if (sel != null) {
                item(key = "hdr-selected-day") {
                    // ux36 issue 3 (vs play-04): the selected-day header joins the
                    // shared section grammar — it was the same bare titleSmall
                    // dialect Home and History had.
                    SectionHeader(TimeFmt.format(sel, pattern = "EEE, MMM d"))
                }
                if (state.selectedSlots.isEmpty()) {
                    // ux34 H2 (vs play-01/05/08): hero empty state instead of a
                    // 40sp emoji + caption apology. ux35 F4: arrives with the
                    // celebration card's scaleIn entrance (280ms).
                    item(key = "cal-empty") {
                        var heroVisible by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) { heroVisible = true }
                        AnimatedVisibility(
                            visible = heroVisible,
                            enter = scaleIn(initialScale = 0.94f, animationSpec = tween(280)),
                        ) {
                            // ux37 issue 4 (vs play-04's Record pairing): the poster
                            // and its action belong together. This hero is pure
                            // caption; its CTA now does the one honest thing the
                            // surface offers — jump back to today (viewModel.goToday,
                            // the same route the month header's 'Today' chip uses).
                            HeroEmptyState(
                                emoji = "🗓️",
                                headline = "Nothing scheduled",
                                sub = if (state.selected != state.today)
                                    "No doses on ${sel}" + " - the day is empty, not the app"
                                else "Pick any day to see its doses",
                                emphasisWord = "Nothing",
                                ctaLabel = "Jump to today",
                                onCta = { viewModel.goToday() },
                            )
                        }
                    }
                }
                // ux37 issue 0 (vs play-04/07): the selected day's slots are ONE
                // panel of divided rows, not one card per slot.
                item(key = "panel-selected-${sel}") {
                    RowGroupPanel(
                        rows = state.selectedSlots.map { slot ->
                            Modifier.animateItem() to @Composable {
                                SlotRowContent(
                                    slot = slot,
                                    clock24h = state.clock24h,
                                    // Past/future days stay read-only badges: Take/Skip remain
                                    // today-only so backfills can't inflate adherence and future
                                    // slots can't be pre-logged (ux37 issue 6 keeps that guard
                                    // intact — the honest past entry lives in History).
                                    actionsEnabled = state.selected == state.today,
                                    onTake = { viewModel.setSlot(slot.med, slot.slotMillis, DoseAction.TAKEN) },
                                    onSkip = { viewModel.setSlot(slot.med, slot.slotMillis, DoseAction.SKIPPED) },
                                    onUndo = { viewModel.undo(slot.med.id, slot.slotMillis) },
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SlotRowContent(
    slot: CalSlot,
    clock24h: Boolean,
    actionsEnabled: Boolean,
    onTake: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // ux37 issue 0: row CONTENT inside the selected-day panel; the panel owns the
    // radius. The row's anatomy (icon chip, two-line body, chip vocabulary) is
    // unchanged from ux21 V3.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
            MedIconChip(slot.med.iconKey, slot.med.colorArgb)
            Column(modifier = Modifier.weight(1f)) {
                Text(slot.med.name, fontWeight = FontWeight.SemiBold)
                Text(
                    TimeFmt.format(slot.slotMillis, clock24h),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            // ux21 V3: chip vocabulary + hues now match Home's StatusChip (Skipped
            // reads desaturated via outline instead of duplicating the greys).
            val (label, color) = when (slot.status) {
                // ux37 issue 1: green = taken (dark puts that hue on `secondary`).
                SlotStatus.TAKEN -> "Taken" to (if (pilloBrand().isDark) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.primary)
                SlotStatus.LATE -> "Late" to MaterialTheme.colorScheme.error
                SlotStatus.SKIPPED -> "Skipped" to MaterialTheme.colorScheme.outline
                SlotStatus.MISSED -> "Missed" to MaterialTheme.colorScheme.error
                SlotStatus.UPCOMING -> "Upcoming" to MaterialTheme.colorScheme.onSurfaceVariant
            }
            StatusBadge(label, color)
            when (slot.status) {
                SlotStatus.UPCOMING, SlotStatus.MISSED -> {
                    if (actionsEnabled) {
                        TextButton(onClick = onTake) { Text("Take") }
                        TextButton(onClick = onSkip) { Text("Skip") }
                    }
                }
                SlotStatus.TAKEN, SlotStatus.LATE, SlotStatus.SKIPPED -> {
                    TextButton(onClick = onUndo) { Text("Undo") }
                }
            }
    }
}
