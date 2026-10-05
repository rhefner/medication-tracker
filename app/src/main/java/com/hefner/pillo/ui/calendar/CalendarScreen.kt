package com.hefner.pillo.ui.calendar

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
import androidx.compose.runtime.remember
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
            // Month header — ux27 B2c: 'Today' chip beside the month title jumps
            // back to the current month; ux27 B2d: nextMonth is future-bound (VM).
            item {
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
            }

            // Weekday labels (Sunday-start) — ux24 Y2d: full names at 10sp so the
            // column mapping is unambiguous (was S M T W T F S with doubled letters).
            item {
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
            }

            // Day grid — ux27 B2a: the whole weight(1f)×aspectRatio cell is the tap
            // target (clickable on the outer Box, padding inside) with a 48dp floor,
            // so the hit box can never shrink below 48dp. ux27 B2b: heat is now a
            // small dot BELOW the day number (alpha ramp kept) so it can't collide
            // with the today (secondaryContainer) / selected (primaryContainer) fills.
            val rows = (state.leadingBlanks + state.days.size + 6) / 7
            items((0 until rows).toList()) { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    (0 until 7).forEach { col ->
                        val idx = row * 7 + col - state.leadingBlanks
                        val day = if (idx in state.days.indices) state.days[idx] else null
                        val isToday = day?.date == state.today
                        val heatAlpha = if (day != null && day.total > 0) {
                            (0.55f * day.taken.toFloat() / day.total).coerceIn(0f, 0.55f)
                        } else 0f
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
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(2.dp)
                                        .background(
                                            when {
                                                day.date == state.selected ->
                                                    MaterialTheme.colorScheme.primaryContainer
                                                isToday ->
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                else -> Color.Transparent
                                            },
                                            CircleShape,
                                        ),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        day.date.dayOfMonth.toString(),
                                        fontSize = 13.sp,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (heatAlpha > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .background(
                                                    MaterialTheme.colorScheme.primary.copy(alpha = heatAlpha),
                                                    CircleShape,
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Selected day slots
            val sel = state.selected
            if (sel != null) {
                item {
                    Text(
                        TimeFmt.format(sel, pattern = "EEE, MMM d"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                if (state.selectedSlots.isEmpty()) {
                    // Pizzazz (ux20 T6): friendly empty state.
                    item {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🗓️", fontSize = 40.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Nothing scheduled",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text("Pick a day to see its doses", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                items(state.selectedSlots, key = { it.slotMillis.toString() + "-" + it.med.id }) { slot ->
                    SlotRow(
                        slot = slot,
                        clock24h = state.clock24h,
                        // Past/future days are read-only badges; Take/Skip stay today-only so
                        // backfills can't inflate adherence and future slots can't be pre-logged.
                        actionsEnabled = state.selected == state.today,
                        onTake = { viewModel.setSlot(slot.med, slot.slotMillis, DoseAction.TAKEN) },
                        onSkip = { viewModel.setSlot(slot.med, slot.slotMillis, DoseAction.SKIPPED) },
                        onUndo = { viewModel.undo(slot.med.id, slot.slotMillis) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SlotRow(
    slot: CalSlot,
    clock24h: Boolean,
    actionsEnabled: Boolean,
    onTake: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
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
                SlotStatus.TAKEN -> "Taken" to MaterialTheme.colorScheme.primary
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
}
