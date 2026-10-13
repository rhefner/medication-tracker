package com.hefner.pillo.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * ux36 issue 2 built this for MedsScreen only; ux37 issue 0 hoists it so EVERY
 * list is one rounded panel with hairline-divided rows instead of a stack of 20dp
 * islands: Home's day buckets and PRN block, History's day groups, Calendar's
 * selected-day slots, Settings' preference rows.
 *
 * Pillo's tracker lists (play-07) and the record panel (play-04) are single panels
 * whose rows are separated by light dividers — no gaps, no per-row card. So this is
 * a `Surface` (no elevation) on the ladder's 20dp card rung carrying row CONTENT
 * (never a whole Card row), with a hairline between adjacent rows and none above
 * the first or below the last, so the panel edge stays clean.
 *
 * Surface rather than Card so a per-row `containerColor` (Home's DUE/MISSED wash)
 * can own its own fill inside the panel without the card's own elevation/tint
 * layers fighting it.
 *
 * Rows arrive as (modifier, content) pairs rather than a ColumnScope slot because
 * the hairline has to sit BETWEEN them and a slot can't know its own position —
 * this keeps each row's own modifier (animateItem, fillMaxWidth) intact, which is
 * how ux35 F4's row motion survives paneling. Compose 1.7.6 has no
 * `item(modifier =)` overload, so animateItem rides the row's own content modifier.
 */
@Composable
fun RowGroupPanel(
    rows: List<Pair<Modifier, @Composable () -> Unit>>,
    modifier: Modifier = Modifier,
) {
    if (rows.isEmpty()) return
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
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
 * ux37 issue 0 (vs play-04/07): a control group (Settings' Theme / Snooze / Sound
 * panels) drawn in the panel's grammar but as ONE row with NO internal hairline.
 * Hairlines belong *between* rows (play-07's panel edge stays clean), so an
 * eyebrow+strip block inside a group is one row, not two divided ones. Named
 * separately from [RowGroupPanel] so the reading stays honest: this is the same
 * panel, carrying exactly one row.
 */
@Composable
fun PanelStrip(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) { content() }
    }
}

/**
 * ux36 issue 2 / ux37 issue 0 (vs play-07): '+ Add …' as row 0 INSIDE the group
 * panel — play-07's '+ Add Trackers' sits in the list, not above it. This is the
 * SHARED shape so the add control reads identically wherever it owns a list.
 */
@Composable
fun AddRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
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
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
