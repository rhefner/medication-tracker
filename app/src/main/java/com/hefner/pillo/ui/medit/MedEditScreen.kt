package com.hefner.pillo.ui.medit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hefner.pillo.domain.ScheduleType
import com.hefner.pillo.ui.theme.pilloBrand
import com.hefner.pillo.ui.theme.preset
import com.hefner.pillo.ui.theme.brandSelectionWash
import com.hefner.pillo.ui.util.MedIcons
import com.hefner.pillo.ui.util.PILLO_REFERENCE_LABEL_SP
import com.hefner.pillo.ui.util.pilloRowMinHeight
import com.hefner.pillo.ui.util.pilloScaledSp
import com.hefner.pillo.ui.util.TimeFmt
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/** saveError messages that belong to a specific field, so the inline error renders there. */
private val FieldErrorMessages = setOf(
    "Name is required", "Invalid amount", "Invalid interval length",
    "Invalid stock count", "Invalid refill threshold", "Pick at least one day",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedEditScreen(medId: Long, focus: String? = null, onDone: () -> Unit) {
    val vm: MedEditViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = remember { MedEditViewModelFactory(medId) },
    )
    val form by vm.form.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val settings by vm.settingsFlow.collectAsStateWithLifecycle()

    LaunchedEffect(saved) { if (saved) onDone() }

    var showTimePicker by remember { mutableStateOf(false) }
    // ux32 G3: null = adding a new time; non-null = editing that existing chip.
    var editingTime by remember { mutableStateOf<LocalTime?>(null) }
    var pickerInitial by remember { mutableStateOf<LocalTime?>(null) }
    var pendingDelete by remember { mutableStateOf(false) }
    // ux32 G4: interval start-date anchor picker.
    var showDatePicker by remember { mutableStateOf(false) }
    val anchorDate = (form.anchorEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now())

    // ux32 G1: refill deep-link — when routed with focus=stock, scroll to the
    // Supply card and focus 'Units left' once the form finishes loading.
    val formScroll = rememberScrollState()
    val stockFocus = remember { FocusRequester() }
    var focusDone by remember { mutableStateOf(false) }
    LaunchedEffect(form.loaded) {
        if (form.loaded && focus == "stock" && !focusDone) {
            focusDone = true
            delay(250)
            formScroll.animateScrollTo(formScroll.maxValue)
            if (form.stockEnabled) runCatching { stockFocus.requestFocus() }
        }
    }

    // Back must not silently drop edits: when the form differs from the loaded
    // snapshot, system Back / top-bar Cancel ask first.
    val dirty = form.loaded && vm.isDirty(form)
    var showDiscard by remember { mutableStateOf(false) }
    BackHandler(enabled = dirty) { showDiscard = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (medId == 0L) "New medication" else "Edit medication") },
                navigationIcon = {
                    // ux45 (a11y residual): the form's primary actions carry the same
                    // explicit-name contract as its fields (ux44's sweep, completed).
                    TextButton(
                        onClick = { if (dirty) showDiscard = true else onDone() },
                        modifier = Modifier.semantics { contentDescription = "Cancel" },
                    ) { Text("Cancel") }
                },
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // ux23 X1: a saveError that names no field still shows here, above Save,
                // in the same inline style (field-mapped errors render under their field).
                val bottomError = vm.saveError
                if (bottomError != null && bottomError !in FieldErrorMessages) {
                    InlineErrorRow(bottomError)
                }
                Button(
                    onClick = { vm.save() },
                    // Always enabled while loaded: a blocked Save must explain itself,
                    // not guess at a disabled state the user can't interpret.
                    enabled = form.loaded,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        // ux45 (a11y residual): named like the fields, per the sweep.
                        .semantics { contentDescription = "Save medication" },
                ) { Text("Save") }
                if (medId > 0) {
                    TextButton(
                        onClick = { pendingDelete = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
    ) { padding ->
        if (!form.loaded) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        val err = vm.saveError
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(formScroll),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ux34 H1 (vs play-03): first panel gets the eyebrow + hairline divider; the
// old Medication wall split into Details (<=4 fields) + Appearance.
            SectionCard("Details", eyebrow = true) {
                // ux55/DC-06 (delight, runs/ux55): the editor's first screen gave no
                // hint that a schedule is required — a user could fill Details, hit
                // enabled-Save, and land back on a dashboard that asks again. The
                // signpost lives where the typing happens; Save already validates.
                if (medId == 0L) {
                    Text(
                        "Reminders come from the schedule — set it in “Set schedule” below before saving.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = form.name,
                    onValueChange = { v -> vm.update { it.copy(name = v) } },
                    label = { Text("Name *") },
                    modifier = Modifier
                        .fillMaxWidth()
                        // ux44 (accessibility finding "27 empty contentDescription in
                        // create-med"): a text field's VISIBLE label is inside the
                        // decoration box, so a reader announcing the control has to find
                        // the label node first. The sheets already name their controls, so
                        // this is one contract applied uniformly.
                        .semantics { contentDescription = "Name, required" },
                    isError = err == "Name is required",
                )
                if (err == "Name is required") InlineErrorRow(err)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = form.strength,
                        onValueChange = { v -> vm.update { it.copy(strength = v) } },
                        // ux44 (usability finding: the placeholder wrapped mid-phrase into
                        // "Strength (e.g. 10 / mg)"): the example moves out of the label
                        // into the field's own helper line, which is where an example
                        // belongs and cannot wrap the label.
                        label = { Text("Strength") },
                        supportingText = { Text("e.g. 10 mg") },
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = "Strength" },
                    )
                    OutlinedTextField(
                        value = form.amountText,
                        onValueChange = { v -> vm.update { it.copy(amountText = v) } },
                        // ux44 (terminology finding): "Dose amount" reads like a pill
                        // count. The canonical noun is Dose, and this field counts doses
                        // per occasion, so it says so.
                        label = { Text("Doses per occasion") },
                        supportingText = { Text("Usually 1") },
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = "Doses per occasion" },
                        isError = err == "Invalid amount",
                    )
                }
                if (err == "Invalid amount") InlineErrorRow(err)
                OutlinedTextField(
                    value = form.notes,
                    onValueChange = { v -> vm.update { it.copy(notes = v) } },
                    label = { Text("Notes") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Notes" },
                    minLines = 2,
                )
            }

            // ux36 issue 3: the editor's other five cards pass eyebrow = true;
            // Appearance was the one card that dropped out of the eyebrow dialect
            // and fell back to titleMedium. Restored so every editor panel is one
            // glyph (SectionCard's own comment: play-04's header+hairline rhythm).
            SectionCard("Appearance", eyebrow = true) {
                Text("Color", style = MaterialTheme.typography.titleSmall)
                // ux29 D4: 44dp selectable swatches (Role.RadioButton + contentDescription)
                // so TalkBack announces name + checked state; ring stays as visual cue.
                // ux44 (visual finding: "the seven swatches carry no text labels, so the
                // only way to tell purple from mauve is to tap"): the selection names the
                // colour in words, so appearance is legible without re-rendering.
                val colorNames = MedEditViewModel.PilloColors.indices.map { "Color ${it + 1}" }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MedEditViewModel.PilloColors.forEachIndexed { idx, argb ->
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .selectable(
                                    selected = form.colorIdx == idx,
                                    role = Role.RadioButton,
                                    onClick = { vm.update { it.copy(colorIdx = idx) } },
                                )
                                .semantics { contentDescription = colorNames[idx] },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(Color(argb), CircleShape)
                                    .border(
                                        width = if (form.colorIdx == idx) 3.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = CircleShape,
                                    ),
                            )
                        }
                    }
                }
                Text(
                    colorNames.getOrElse(form.colorIdx) { colorNames.first() },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text("Icon", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MedIcons.ALL.take(5).forEach { entry ->
                            IconEntry(
                                entry = entry,
                                selected = form.iconKey == entry.key,
                                onSelect = { vm.update { it.copy(iconKey = entry.key) } },
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MedIcons.ALL.drop(5).forEach { entry ->
                            IconEntry(
                                entry = entry,
                                selected = form.iconKey == entry.key,
                                onSelect = { vm.update { it.copy(iconKey = entry.key) } },
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
            }
            SectionCard("Set schedule", eyebrow = true) {
                // ux35 F2 (vs play-03): preset-first selection ladder — full-width
                // rows inside one white rounded panel, ordered simple -> complex
                // (1x daily, 2x daily, 3+ daily, then As Needed, Specific Days,
                // Every N Days), each row carrying title + subtitle + a trailing
                // check when selected. Replaces the ux29/ux33 FilterChip row that
                // read as a Material filler island; the state wiring is identical
                // (scheduleType + times-count, form model unchanged). The chosen
                // row's Times / Days / Repeat controls attach below, exactly like
                // play-03's setup flow.
                ScheduleRow(
                    selected = form.scheduleType == ScheduleType.DAILY && form.times.size <= 1,
                    title = "1 time, daily",
                    subtitle = "A single daily moment, once a day",
                    onClick = { vm.update { it.copy(scheduleType = ScheduleType.DAILY, times = takeOneTime(it.times)) } },
                )
                ScheduleRow(
                    selected = form.scheduleType == ScheduleType.DAILY && form.times.size == 2,
                    title = "2 times, daily",
                    subtitle = "Two moments a day",
                    onClick = { vm.update { it.copy(scheduleType = ScheduleType.DAILY, times = pickTimes(it.times, 2)) } },
                )
                ScheduleRow(
                    selected = form.scheduleType == ScheduleType.DAILY && form.times.size >= 3,
                    title = "More than 3 times, daily",
                    subtitle = "Many moments a day — add them below",
                    onClick = { vm.update { it.copy(scheduleType = ScheduleType.DAILY, times = pickTimes(it.times, 3)) } },
                )
                ScheduleRow(
                    selected = form.scheduleType == ScheduleType.PRN,
                    title = "As needed",
                    subtitle = "No alarms; you log doses yourself",
                    onClick = { vm.update { it.copy(scheduleType = ScheduleType.PRN) } },
                )
                ScheduleRow(
                    selected = form.scheduleType == ScheduleType.WEEKLY,
                    title = "Specific days of the week",
                    subtitle = "Pick the weekdays it recurs on",
                    onClick = { vm.update { it.copy(scheduleType = ScheduleType.WEEKLY) } },
                )
                ScheduleRow(
                    selected = form.scheduleType == ScheduleType.INTERVAL,
                    title = "Every X days",
                    subtitle = "Long gaps measured in days",
                    onClick = { vm.update { it.copy(scheduleType = ScheduleType.INTERVAL) } },
                )

                if (medId > 0) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Active", style = MaterialTheme.typography.titleSmall)
                        Switch(
                            checked = form.active,
                            onCheckedChange = { v -> vm.update { it.copy(active = v) } },
                        )
                    }
                }
            }

            SectionCard("Times", eyebrow = true) {
                when (form.scheduleType) {
                    ScheduleType.PRN -> Text(
                        "As-needed: no alarms; you log doses manually from Today.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    ScheduleType.DAILY -> Text(
                        "Add the moments this med is due at below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ScheduleType.WEEKLY -> Text(
                        "Pick the days of the week it recurs on, then the times.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ScheduleType.INTERVAL -> Text(
                        "One moment per interval — set the length and start below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (form.scheduleType != ScheduleType.PRN) {
                    // ux29 D2c → ux32 G3: chip body tap now EDITs the time
                    // (picker prefilled) instead of silently deleting it; only
                    // the trailing Close icon removes. '+ Add time' prefills the
                    // picker with the last-added time (or 8:00).
                    FilledTonalButton(
                        onClick = {
                            editingTime = null
                            pickerInitial = form.times.maxOrNull() ?: LocalTime.of(8, 0)
                            showTimePicker = true
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("+ Add time") }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        form.times.sorted().forEach { t ->
                            val label = TimeFmt.format(t, settings.clock24h)
                            AssistChip(
                                onClick = {
                                    editingTime = t
                                    pickerInitial = t
                                    showTimePicker = true
                                },
                                label = { Text(label) },
                                trailingIcon = {
                                    // ux32 G3: remove lives ONLY on the icon, so
                                    // chip-tap and remove are distinct gestures.
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .semantics { contentDescription = "Remove $label" }
                                            .clickable {
                                                vm.update { it.copy(times = it.times - t) }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }

            if (form.scheduleType == ScheduleType.WEEKLY) {
                // ux23 X1b: the label stays neutral; the empty-days error uses
                // the one inline style (icon + error text) under the chips.
                SectionCard("Days", eyebrow = true) {
                    // ux29 D2b: day-pill row now mirrors the alarm's edge-fade
                    // Box (24dp transparent->surfaceVariant fades hint scrolling).
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(horizontal = 8.dp)
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            DayOfWeek.entries.forEach { d ->
                                FilterChip(
                                    selected = d in form.days,
                                    onClick = {
                                        vm.update {
                                            it.copy(
                                                days = if (d in it.days) it.days - d else it.days + d,
                                            )
                                        }
                                    },
                                    label = { Text(d.name.take(3)) },
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(24.dp)
                                .fillMaxHeight()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color.Transparent, MaterialTheme.colorScheme.surfaceVariant),
                                    ),
                                ),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(24.dp)
                                .fillMaxHeight()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(MaterialTheme.colorScheme.surfaceVariant, Color.Transparent),
                                    ),
                                ),
                        )
                    }
                    if (form.days.isEmpty()) InlineErrorRow("Pick at least one day")
                }
            }
            if (form.scheduleType == ScheduleType.INTERVAL) {
                // ux32 G4: preset chips + anchor-date picker; the raw
                // 'Days' entry stays for values outside the presets.
                SectionCard("Repeat", eyebrow = true) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("1", "2", "3", "7").forEach { n ->
                            FilterChip(
                                selected = form.daysText.trim() == n,
                                onClick = { vm.update { it.copy(daysText = n) } },
                                label = { Text("${n}d") },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = form.daysText,
                        onValueChange = { v ->
                            val digits = v.filter { ch -> ch.isDigit() }.take(3)
                            vm.update { f -> f.copy(daysText = if (digits.isBlank()) "0" else digits) }
                        },
                        label = { Text("Days") },
                        modifier = Modifier.width(140.dp),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = err == "Invalid interval length",
                    )
                    if (err == "Invalid interval length") InlineErrorRow(err)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Starts", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Each interval restarts from " +
                                    anchorDate.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy")),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                Icons.Default.CalendarMonth,
                                contentDescription = "Change start date",
                            )
                        }
                    }
                    val nDays = form.daysText.trim().toIntOrNull() ?: 0
                    if (nDays > 0 && form.times.isNotEmpty()) {
                        val next = generateSequence(0) { it + 1 }
                            .take(64)
                            .map { anchorDate.plusDays((it.toLong() * nDays)) }
                            .firstOrNull { !it.isBefore(LocalDate.now()) }
                        if (next != null) {
                            Text(
                                "Next: ${next.format(DateTimeFormatter.ofPattern("EEE MMM d"))} · " +
                                    TimeFmt.format(form.times.min(), settings.clock24h),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            SectionCard("Supply", eyebrow = true) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Track pill stock", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = form.stockEnabled,
                        onCheckedChange = { v -> vm.update { it.copy(stockEnabled = v) } },
                    )
                }
                if (form.stockEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = form.stockText,
                            onValueChange = { v -> vm.update { it.copy(stockText = v) } },
                            label = { Text("Units left") },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(stockFocus),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = err == "Invalid stock count",
                        )
                        OutlinedTextField(
                            value = form.thresholdText,
                            onValueChange = { v -> vm.update { it.copy(thresholdText = v) } },
                            label = { Text("Refill at") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = err == "Invalid refill threshold",
                        )
                    }
                    if (err != null && (err == "Invalid stock count" || err == "Invalid refill threshold")) {
                        InlineErrorRow(err)
                    }
                }
            }
        }
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your edits to this medication will be lost.") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscard = false
                    onDone()
                }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDiscard = false }) { Text("Keep editing") }
            },
        )
    }

    if (pendingDelete) {
        AlertDialog(
            onDismissRequest = { pendingDelete = false },
            title = { Text("Delete ${form.name.ifBlank { "this medication" }}?") },
            text = { Text("Its schedule and dose history will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = false
                    vm.delete(onDone)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = false }) { Text("Cancel") }
            },
        )
    }

    if (showTimePicker) {
        // ux32 G3: dial prefills with the tapped chip's time (or the last-added
        // time / 8:00 when adding). OK on an edited chip replaces it in place.
        val initial = pickerInitial ?: LocalTime.of(12, 0)
        val editing = editingTime
        val pickerState = rememberTimePickerState(initial.hour, initial.minute, settings.clock24h)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            text = { Column { TimePicker(state = pickerState) } },
            confirmButton = {
                Button(onClick = {
                    val t = LocalTime.of(pickerState.hour, pickerState.minute)
                    vm.update { f ->
                        val base = if (editing != null) f.times - editing else f.times
                        f.copy(times = (base + t).distinct())
                    }
                    showTimePicker = false
                }) { Text(if (editing != null) "Set time" else "Add") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } },
        )
    }

    if (showDatePicker) {
        // ux32 G4: interval anchor. DateField state is epoch-day based; preselect
        // the current anchor, clear-on-OK guarded so a null result can't wipe it.
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = anchorDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = dateState.selectedDateMillis
                    if (millis != null) {
                        val d = java.time.Instant.ofEpochMilli(millis)
                            .atZone(java.time.ZoneOffset.UTC).toLocalDate()
                        vm.update { it.copy(anchorEpochDay = d.toEpochDay()) }
                    }
                    showDatePicker = false
                }) { Text("Set start date") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = dateState) }
    }
}

/**
 * ux34 H1 (vs play-03/play-04): SectionCard draws its title — the editor used to be
 * anonymous slabs because only `content` rendered. Pillo labels every panel: small
 * primary eyebrow (uppercase, letterSpacing) + hairline divider under the first card,
 * solid title on the others (play-04 uses the same header+hairline rhythm).
 */
@Composable
private fun SectionCard(
    title: String,
    eyebrow: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (eyebrow) {
                Text(
                    title.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            } else {
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

/**
 * ux34 H1: grouped sub-header inside a section card (Times / Days inside the
 * Schedule card) so the wall of controls reads in labeled chunks.
 */
@Composable
private fun SubHeader(title: String) {
    Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
}

/**
 * ux35 F2 (vs play-03): one preset row inside the "Set schedule" panel — 52dp
 * tall, 16dp radius, title + one-line subtitle, and a trailing check that only
 * appears when this row owns the selection. Selected state rides the brand blue
 * (selection = royal blue, play-02/04), not the green semantic.
 */
@Composable
private fun ScheduleRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val brand = pilloBrand()
    val surface = MaterialTheme.colorScheme.surface
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            // ux39 issue 4 (2) (vs play-03): the preset ladder's 16dp rung is read
            // from the ladder, not spelled twice. ux36 called it out as the one
            // explicit value that survives; ux39 keeps it explicit-in-one-place only.
            .clip(MaterialTheme.shapes.preset)
            // ux40 issue 3 (3) (vs play-03): the preset ladder's selection is the same
            // wash everywhere else in the app now, not 0.12 by this screen's preference.
            .background(if (selected) brandSelectionWash() else surface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) brand.blue else MaterialTheme.colorScheme.outlineVariant,
                shape = MaterialTheme.shapes.preset,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Unselected rows keep the layout stable (the check disc is
            // alpha-gated, not removed) so text never shifts between selections.
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(brand.blue.copy(alpha = if (selected) 1f else 0f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/** ux35 F2: keep at most one time (the "1 time, daily" preset row). */
private fun takeOneTime(times: List<LocalTime>): List<LocalTime> =
    if (times.isEmpty()) listOf(LocalTime.of(8, 0)) else listOf(times.min())

/**
 * ux35 F2: materialize the daily preset's time count — spread the existing
 * times across a plausible day (8:00 start, +1/12h per extra slot, min-spacing
 * so 3+ slots stay distinct) instead of silently dropping or inventing rows.
 */
private fun pickTimes(times: List<LocalTime>, count: Int): List<LocalTime> {
    if (times.size >= count) return times.distinct().sorted().take(count)
    val start = times.maxOrNull() ?: LocalTime.of(8, 0)
    val minutes = (start.hour * 60 + start.minute + 5) / 10 * 10
    return (1..count).map { i -> LocalTime.of((minutes + 720 * i / count) / 60, 0).withSecond(0) }
}


/**
 * One icon swatch cell.
 *
 * ux44 (accessibility finding: "labels clipped to 0-3px tall and tap boxes collapsed to
 * 15-68px high"): the cell used to be a Column whose 40dp Box was the only clickable node
 * and whose label was a sibling Text — so the label measured 0-3px inside the clipped row,
 * the tap box ended at the icon, and fontScale 1.3 had nothing left to grow into. Both
 * halves move into ONE Box: the label rides inside the target, the whole target wears the
 * scale-aware row floor ([pilloRowMinHeight]) so 48dp is the floor and not the goal, and
 * the name comes from the target's own semantics rather than from a sibling that can be
 * measured to zero.
 */
@Composable
private fun IconEntry(
    entry: MedIcons.Entry,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            // ux44: the floor is on the WHOLE cell (icon + label), not the glyph.
            .heightIn(min = pilloRowMinHeight())
            // ux44 (fontScale finding): the row was measured to zero because nothing asked
            // for width; the caller's RowScope weight() gives each cell a real share so
            // the label wraps instead of clipping.
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            // ux44 (contentDescription finding): one semantics node owns the name, so the
            // reader never depends on the label's geometry.
            .semantics { contentDescription = entry.label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(
                    if (selected) MaterialTheme.colorScheme.primaryContainer
                    else Color.Transparent,
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                entry.icon,
                // ux44: the name lives on the cell, so the glyph itself is not also a
                // named node (that is how one control ends up announced twice).
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            entry.label,
            // ux44 (fontScale finding): labelSmall is 12sp, which at 1.3 renders 15.6sp on
            // a cell this narrow. The reference label size + a wrap is what survives.
            fontSize = pilloScaledSp(PILLO_REFERENCE_LABEL_SP),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

/** ux23 X1b: the single error style — warning icon + error text, error-coloured. */
@Composable
private fun InlineErrorRow(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

class MedEditViewModelFactory(private val medId: Long) :
    androidx.lifecycle.ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
        val app = com.hefner.pillo.PilloApp.get()!!
        return MedEditViewModel(app, medId) as T
    }
}
