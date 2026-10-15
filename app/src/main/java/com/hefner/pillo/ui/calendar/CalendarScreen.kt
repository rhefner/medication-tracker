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
import androidx.compose.ui.platform.testTag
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
import com.hefner.pillo.domain.UxDecision
import com.hefner.pillo.ui.theme.BrandHeatLabels
import com.hefner.pillo.ui.theme.BrandHeatRamp
import com.hefner.pillo.ui.theme.brandHeatInk
import com.hefner.pillo.ui.theme.brandHeatInkOn
import com.hefner.pillo.ui.theme.heatStep
import com.hefner.pillo.domain.Schedule
import com.hefner.pillo.domain.ScheduleType
import java.time.ZonedDateTime
import com.hefner.pillo.ui.components.MedIconChip
import com.hefner.pillo.ui.components.MedSheet
import com.hefner.pillo.ui.components.MedSheetData
import com.hefner.pillo.ui.components.PanelRow
import com.hefner.pillo.ui.components.PastDoseSheet
import com.hefner.pillo.ui.components.SkeletonPanel
import com.hefner.pillo.ui.components.panelRow
import com.hefner.pillo.ui.components.RowGroupPanel
import com.hefner.pillo.ui.theme.brandHeatSelection
import com.hefner.pillo.ui.theme.pilloBrand
import com.hefner.pillo.ui.theme.pilloGroupGap
import com.hefner.pillo.ui.components.SectionHeader
import com.hefner.pillo.ui.components.HeroEmptyState
import com.hefner.pillo.ui.theme.pilloBrand
import com.hefner.pillo.ui.util.StatusBadge
import com.hefner.pillo.ui.util.TimeFmt
import com.hefner.pillo.ui.util.intervalDaysPhrase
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
    // ux37 issue 1 (vs play-04) + ux42 issue 0 (vs play-04): the SELECTED day is the
    // calendar's selection cue and must be blue in both schemes. This is an INTENSITY
    // surface — play-04's grid — where the app's one 0.16f card wash is invisible
    // behind the heat circle, so it wears the brand's named heat rung (0.55f, owned by
    // Theme.kt) rather than this screen's own number. Not a consumer of
    // brandSelectionWash(), and that is now stated where both rungs live.
    val brandSelection = brandHeatSelection()
    // ux38 issue 0 (vs play-07): the selected day's rows get the same destination the
    // other lists give; the sheet explains the slot (which med, which slot, what the
    // log says) instead of leaving the row as read-only text on past days.
    var detailSlot by remember { mutableStateOf<CalSlot?>(null) }
    var showPastDose by remember { mutableStateOf(false) }
    // ux38 issue 1 (1) (vs play-04): Calendar is the one browse surface with NO load
    // state — CalendarState had no `loading` member, so the first frame painted a whole
    // month of total=0 heat cells under "the day is empty, not the app". play-04's
    // rule: a calendar is populated or silent.
    val loading = state.loading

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
            // ux43 issue 5 (vs play-03): the list carries a testTag so the instrumented
            // layer can address the row set by name. Compose 1.7.6 has Modifier.testTag
            // but no testTagsAsResourceId (that is the newer platform accessor the fix
            // field named), so the honest seam is testTag — onNodeWithTag resolves it.
            modifier = Modifier
                .testTag("calendar-list")
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(padding)
                .padding(horizontal = 16.dp),
            // ux38 issue 5 (3) (vs play-06/07): an 8dp lattice, not a flat 10. The
            // reference separates panels by 8dp and lets the panel's own dividers do
            // the separating inside it; here every gap was 10dp, so header->panel,
            // panel->panel and panel->header read identically.
            verticalArrangement = Arrangement.spacedBy(pilloGroupGap()),
        ) {
            // ux33 F3 (vs play-04): one rounded Card wraps the month header,
            // weekday rail, day grid and the heat legend. Heat now renders as a
            // day-sized (28dp) filled circle BEHIND the numeral with a 4-step
            // alpha ramp, so the adherence signal survives a glance.
            item(key = "calendar-card") {
                // ux61 (expert critics): in dark the default card container sat
                // on the canvas at ~one shade — the primary critic read the
                // whole grid as "dark grey on dark grey". Lift the grid card a
                // full container rung in both schemes.
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                ) {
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
                        // ux38 issue 1 (1) (vs play-04): while the first combine
                        // emission is in flight, every cell's `total` is 0, so the
                        // grid is a month of blank heat cells — an apologetic browse
                        // surface. Draw the day numbers only (silent) until data lands.
                        val drawingHeat = !loading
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
                                    // ux38 issue 3 (1): a day whose only coverage came
                                    // from a back-dose is not "covered as scheduled";
                                    // the cell says so with the same word the row uses.
                                    val dayBackfilled = day?.slots?.any { it.backfilled } == true
                                    // ux43 issue 1 (vs play-04): the RAMP is brand-owned
                                    // now (BrandHeatRamp / heatStep), the way ux42 moved
                                    // the SELECTION rung. Four literals here were the same
                                    // grammar half-owned; play-04's point is that the
                                    // intensity encoding IS the data.
                                    val heatAlpha =
                                        if (!drawingHeat || day == null || day.total == 0) 0f
                                        else heatStep(day.taken, day.total)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .heightIn(min = 48.dp)
                                            .then(
                                                if (day != null) {
                                                    // ux40 issue 1 (2) (vs play-06/07):
                                                    // this is the only large clickable
                                                    // region in the app whose ENTIRE
                                                    // meaning is colour — heat alpha plus
                                                    // an 8dp back-dated dot — so the cell
                                                    // states its own heat as a number.
                                                    // play-04 states adherence as numbers
                                                    // with a legend; this converts the
                                                    // alpha into that claim.
                                                    Modifier
                                                        .clickable { viewModel.select(day.date) }
                                                        .semantics {
                                                            contentDescription =
                                                                "${day.date.dayOfMonth}, " +
                                                                "${day.taken} of ${day.total} taken" +
                                                                if (dayBackfilled) ", back-dated" else "" +
                                                                if (isToday) ", today" else "" +
                                                                if (day.date == state.selected) ", selected" else ""
                                                        }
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
                                                            // ux49 (dark audit, runs/ux48):
                                                            // a 0% day with doses
                                                            // scheduled is INFORMATION —
                                                            // a transparent circle made
                                                            // the whole month read
                                                            // heat-less. Quiet visible
                                                            // rung for "scheduled, none
                                                            // taken"; days with nothing
                                                            // scheduled stay empty.
                                                            when {
                                                                heatAlpha > 0f ->
                                                                    heatBlue.copy(alpha = heatAlpha)
                                                                day.total > 0 ->
                                                                    MaterialTheme.colorScheme.surfaceVariant
                                                                else ->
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
                                                        // ux43 issue 1: the ink switch is
                                                        // one brand predicate (the poster's
                                                        // own ink, not an ad-hoc literal),
                                                        // not a threshold the screen owns.
                                                        color = if (brandHeatInkOn(heatAlpha)) {
                                                            brandHeatInk()
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurface
                                                        },
                                                    )
                                                }
                                            }
                                            // ux39 issue 2 (4) (vs play-07): the day grid
                                            // and the day panel must state the same
                                            // fact. `dayBackfilled` was computed here,
                                            // then never drawn, so the cell claimed a
                                            // covered day and the panel below said it
                                            // was covered by back-filled rows. One dot
                                            // in the cell's own corner says what the
                                            // panel already says — the same error hue
                                            // the LATE/'Back-dated' badge wears, so no
                                            // new vocabulary is invented.
                                            if (dayBackfilled) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(6.dp)
                                                        .size(8.dp)
                                                        .background(
                                                            MaterialTheme.colorScheme.error,
                                                            CircleShape,
                                                        ),
                                                )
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
                            // ux43 issue 1 (vs play-04): the legend reads the brand's
                            // ramp (BrandHeatRamp) instead of restating the same four
                            // alphas as string pairs. One owned ladder, three readings
                            // (cell, legend, ink) — no screen-local when.
                            BrandHeatLabels.forEachIndexed { i, label ->
                                val alpha = BrandHeatRamp[i + 1]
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
                        // ux62 (expert critic r3): the legend floated with no
                        // key — readers paired the dots to the wrong day marks.
                        Text(
                            "day shade = how much of the day's dose was taken",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }

            // Selected day slots
            val sel = state.selected
            // ux38 issue 1 (1) (vs play-04): the day panel is what "is the day empty?"
            // is actually answered by, so while loading it draws 6 skeleton day cells
            // and NO hero — the answer arrives with the data, not as a caption.
            if (loading) {
                item(key = "cal-loading") {
                    CalendarSkeletonDays()
                }
            } else if (sel != null) {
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
                            // ux38 issue 0 (vs play-07): Take/Skip stay inline (child
                            // buttons win the hit test) and the row itself gains the
                            // detail target every other list now carries — the day's
                            // slots stop being read-only text.
                            PanelRow(
                                modifier = Modifier.animateItem(),
                                onClick = { detailSlot = slot },
                            ) {
                                SlotRowContent(
                                    slot = slot,
                                    clock24h = state.clock24h,
                                    // Past/future days stay read-only badges: Take/Skip remain
                                    // today-only so backfills can't inflate adherence and future
                                    // slots can't be pre-logged (ux37 issue 6 keeps that guard
                                    // intact — the honest past entry lives in History).
                                    actionsEnabled = state.selected == state.today,
                                    // ux43 issue 2 (vs play-04): Take/Skip stayed
                                    // today-only; UNDO did not. Now one rule, read from
                                    // UxDecision.undoOffered like Home's and History's
                                    // gates already implement it: the calendar cannot
                                    // offer a silent destructive write on a row three
                                    // months old next to the very chip that says why
                                    // that age is dishonest.
                                    undoEnabled = state.selected != null &&
                                        UxDecision.undoOffered(state.selected!!, state.today),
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

    // ux38 issue 0 (vs play-07): the row's destination.
    detailSlot?.let { slot ->
        SlotDetailSheet(slot = slot, clock24h = state.clock24h, onDismiss = { detailSlot = null })
    }
}

/**
 * ux38 issue 1 (1) (vs play-04): the calendar's load state is its own shape — six
 * quiet day cells, not a list skeleton. The month grid is already drawn (silent), so
 * this fills the one region whose answer is genuinely pending: the selected day.
 */
@Composable
private fun CalendarSkeletonDays() {
    SectionHeader("Loading this day")
    SkeletonPanel(rows = 2, modifier = Modifier.padding(top = 4.dp))
}

/** Schedule in words — the same vocabulary Meds' row sub-line uses. */
private fun scheduleSummaryOf(s: Schedule, clock24h: Boolean): String {
    val fmt = java.time.format.DateTimeFormatter.ofPattern(if (clock24h) "HH:mm" else "h:mm a")
    return when (s.type) {
        ScheduleType.PRN -> "As needed"
        ScheduleType.DAILY -> "Daily at " + s.times.joinToString(", ") { it.format(fmt) }
        ScheduleType.WEEKLY -> {
            val days = s.daysOfWeek.sortedBy { it.value }
                .joinToString(", ") { it.name.take(3).replaceFirstChar { c -> c.uppercase() } }
            (if (days.isBlank()) "Weekly" else "$days at ") + s.times.joinToString(", ") { it.format(fmt) }
        }
        ScheduleType.INTERVAL -> "${intervalDaysPhrase(s.intervalDays)} at " + s.times.joinToString(", ") { it.format(fmt) }
    }
}

/**
 * ux38 issue 0: the slot's destination. Reuses the med sheet (schedule, supply, next
 * slots, its history) because the row's question is the med's question; the extra
 * facts specific to THIS slot — its time and whether it was logged late — are stated
 * on the row's own status line and in the row itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SlotDetailSheet(slot: CalSlot, clock24h: Boolean, onDismiss: () -> Unit) {
    val med = slot.med
    MedSheet(
        data = MedSheetData(
            name = med.name,
            strength = med.strength,
            amount = med.amount,
            icon = { MedIconChip(med.iconKey, med.colorArgb) },
            nextSlots = listOf(TimeFmt.format(slot.slotMillis, clock24h)),
            scheduleSummary = scheduleSummaryOf(med.schedule, clock24h),
            active = med.active,
            stockTracking = med.stockTrackingEnabled,
            stockCount = med.stockCount,
            refillThreshold = med.refillThreshold,
            prn = med.schedule.type == ScheduleType.PRN,
            notes = med.notes,
        ),
        onEditMedication = onDismiss,
        onOpenHistory = onDismiss,
        onDismiss = onDismiss,
    )
}

@Composable
private fun SlotRowContent(
    slot: CalSlot,
    clock24h: Boolean,
    actionsEnabled: Boolean,
    undoEnabled: Boolean,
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
                // ux38 issue 3 (1) (vs play-04): a back-filled row always lands in
                // LATE by the same >1h rule, so "Late" alone hides the more important
                // fact — this was logged from History after the day passed.
                SlotStatus.LATE -> if (slot.backfilled) "Back-dated" to MaterialTheme.colorScheme.error
                    else "Late" to MaterialTheme.colorScheme.error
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
                    if (undoEnabled) {
                        TextButton(onClick = onUndo) { Text("Undo") }
                    }
                }
            }
    }
}
