package com.hefner.pillo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import com.hefner.pillo.domain.UxDecision
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * ux38 issue 3 (2): the shared "Add past dose" sheet. ux37 shipped this inside
 * `HistoryScreen.kt`, so it could only be reached from the one screen that already
 * has rows — the empty log and any filtered-away view lost the affordance
 * entirely (iter38 issue 3). Hoisted here unchanged in behaviour: same window rule,
 * same med + day stepper + `TimePicker` shape, same submit tuple. What changed is
 * WHO can call it: History, and now Home's confirmed-empty branch too.
 */

/** How far back the honest past entry may reach: the app's ONE log window (ux43). */
const val PastDoseWindowDays: Long = UxDecision.LOG_WINDOW_DAYS

/** One active med offered by the sheet. `amount` is the dose the stock math uses. */
data class PastDoseOption(
    val id: Long,
    val name: String,
    val amount: String,
    val stockCount: Int,
    val tracked: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PastDoseSheet(
    options: List<PastDoseOption>,
    clock24h: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Long, LocalDate, LocalTime) -> Unit,
) {
    var medId by remember { mutableStateOf(options.firstOrNull()?.id) }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val windowStart = remember(today) { today.minusDays(PastDoseWindowDays - 1) }
    var day by remember { mutableStateOf(today.minusDays(1)) }
    val timeState = rememberTimePickerState(is24Hour = clock24h)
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
            options.forEach { opt ->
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
                    "The window History shows (last $PastDoseWindowDays days)",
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
                        medId?.let { onSubmit(it, day, LocalTime.of(timeState.hour, timeState.minute)) }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Log dose") }
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        }
    }
}
