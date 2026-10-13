package com.hefner.pillo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hefner.pillo.ui.theme.pilloBrand
import com.hefner.pillo.ui.util.StatusBadge
import com.hefner.pillo.ui.util.TimeFmt

/**
 * What "what is this and when is it due?" resolves to. ux38 issue 0 (vs play-07):
 * play-07's rows are destinations — the tracker row opens its detail. ux37 gave
 * History's log rows exactly that (row -> `LogDetailSheet`) and then left Home's
 * dose buckets and the Meds list with NO row-level target at all, so the med's whole
 * life (schedule, stock, notes, its own history) was reachable only through an
 * edit/delete icon in a trailing block. This is that destination, shared by every
 * surface whose rows own a med, so one question answers the same way everywhere.
 *
 * Deliberately not a nav route: like ux37's log sheet, the payload is one med, the
 * graph has no sheet host, and every action here is a route the app already owns.
 */
data class MedSheetData(
    val name: String,
    val strength: String,
    val amount: String,
    val icon: @Composable () -> Unit,
    /** Next scheduled slots, already formatted for the clock; empty for PRN. */
    val nextSlots: List<String>,
    val scheduleSummary: String,
    val active: Boolean,
    val stockTracking: Boolean,
    val stockCount: Int,
    val refillThreshold: Int,
    val prn: Boolean,
    val notes: String = "",
    val lastTakenLabel: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedSheet(
    data: MedSheetData,
    onEditMedication: () -> Unit,
    onLogDose: (() -> Unit)? = null,
    onLogPastDose: (() -> Unit)? = null,
    onOpenHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                data.icon()
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        data.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val sub = listOf(data.strength, data.amount).filter { it.isNotBlank() }.joinToString(" · ")
                    if (sub.isNotBlank()) {
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                StatusBadge(
                    if (data.active) "Active" else "Archived",
                    if (data.active) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionHeader("Schedule")
            DetailRow("Pattern", data.scheduleSummary)
            if (data.nextSlots.isEmpty()) {
                DetailRow("Next", if (data.prn) "As needed — no scheduled slot" else "None scheduled")
            } else {
                data.nextSlots.forEachIndexed { i, s ->
                    DetailRow(if (i == 0) "Next" else "Then", s)
                }
            }
            if (data.lastTakenLabel != null) DetailRow("Last taken", data.lastTakenLabel)

            SectionHeader("Supply")
            DetailRow(
                "Stock",
                when {
                    !data.stockTracking -> "Not tracked"
                    data.stockCount <= data.refillThreshold -> "${data.stockCount} left - refill at ${data.refillThreshold}"
                    else -> "${data.stockCount} left"
                },
            )
            if (data.notes.isNotBlank()) DetailRow("Notes", data.notes)

            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (data.prn && onLogDose != null) {
                    OutlinedButton(onClick = onLogDose, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text("Log dose", fontWeight = FontWeight.SemiBold)
                    }
                }
                if (!data.prn && onLogPastDose != null) {
                    OutlinedButton(onClick = onLogPastDose, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text("Log past dose", fontWeight = FontWeight.SemiBold)
                    }
                }
                TextButton(onClick = onEditMedication, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Edit medication", fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onOpenHistory, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("This medication's history")
                }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text("Close")
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
