package com.hefner.pillo.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.hefner.pillo.ui.util.MedIcons
import com.hefner.pillo.ui.util.StatusBadge
import com.hefner.pillo.ui.util.TimeFmt
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(viewModel: CalendarViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // ux21 V4: app bar hides on scroll down, reappears on scroll up.
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState())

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
        topBar = { TopAppBar(title = { Text("Schedule") }, scrollBehavior = scrollBehavior) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Month header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = { viewModel.prevMonth() }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                    }
                    Text(state.month.format(monthFmt), style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { viewModel.nextMonth() }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                    }
                }
            }

            // Weekday labels (Sunday-start)
            item {
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("S", "M", "T", "W", "T", "F", "S").forEach { label ->
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Day grid
            val rows = (state.leadingBlanks + state.days.size + 6) / 7
            items((0 until rows).toList()) { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    (0 until 7).forEach { col ->
                        val idx = row * 7 + col - state.leadingBlanks
                        val day = if (idx in state.days.indices) state.days[idx] else null
                        val isToday = day?.date == state.today
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .padding(2.dp)
                                .then(
                                    if (day != null) {
                                        Modifier
                                            .background(
                                                if (day.date == state.selected) MaterialTheme.colorScheme.primaryContainer
                                                else Color.Transparent,
                                                CircleShape,
                                            )
                                            .border(
                                                width = if (isToday) 1.5.dp else 0.dp,
                                                color = MaterialTheme.colorScheme.primary,
                                                shape = CircleShape,
                                            )
                                            .clickable { viewModel.select(day.date) }
                                    } else Modifier,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (day != null) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        day.date.dayOfMonth.toString(),
                                        fontSize = 13.sp,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                        color = when {
                                            day.total > 0 && day.taken >= day.total -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    if (day.total > 0) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            repeat(minOf(3, day.total)) { i ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(4.dp)
                                                        .background(
                                                            if (i < day.taken) MaterialTheme.colorScheme.primary
                                                            else MaterialTheme.colorScheme.outline,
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
            Icon(
                MedIcons.icon(slot.med.iconKey),
                contentDescription = MedIcons.label(slot.med.iconKey),
                tint = Color(slot.med.colorArgb.toInt()).takeIf { c -> c.alpha > 0f }
                    ?: MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 10.dp),
            )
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
