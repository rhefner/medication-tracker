package com.hefner.pillo.ui.util

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hefner.pillo.ui.theme.pilloBrand

/**
 * Shared non-interactive status badge: no ripple, no click handling,
 * doesn't announce as a button. Extracted from HomeScreen's StatusChip.
 *
 * ux35 F1 (vs play-06): chips read as pills — play-04/06 encode status in fully
 * rounded badges, so the old 8dp slab became a 50% pill.
 */
@Composable
fun StatusBadge(label: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color.Transparent,
        contentColor = color,
        shape = CircleShape,
        border = BorderStroke(1.dp, color),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/**
 * ux39 issue 2 (1) (vs play-07): play-07's row is icon + name + ONE short meta +
 * chevron, and the status is a CHIP there. This app said the same facts as prose in
 * the meta line — ` · Back-dated` appended to Home's dose row and History's log meta —
 * so one fact had three dialects (Calendar had already chosen the chip) and the prose
 * version was the one that fought the row's width. `StatusVariant` names the set so
 * the chip vocabulary is one owner instead of a label someone guesses.
 */
enum class StatusVariant(val label: String) {
    Taken("Taken"),
    Late("Late"),
    BackDated("Back-dated"),
    Snoozed("Snoozed"),
    Skipped("Skipped"),
    Missed("Missed"),
    Due("Due"),
    Upcoming("Upcoming"),
    Expired("Expired"),
    ;

    /**
     * The app's own hue semantics, resolved once: green = taken, blue = you-are-here /
     * adherence, error = overdue or out-of-band, outline = resolved-quietly, tertiary =
     * the reminder kind. Dark keeps the taken hue on `secondary` per ux37.
     *
     * ux40 issue 3 (2) (vs play-07): this is STATE ink, and it is the app's only place
     * that blue is a status word. SectionHeader's `yellowOnSurface` owns the VALUE role,
     * so one surface never carries gold emphasis and blue emphasis for the same job.
     */
    @Composable
    fun color(): Color {
        val brand = pilloBrand()
        val scheme = MaterialTheme.colorScheme
        val takenInk = if (brand.isDark) scheme.secondary else scheme.primary
        return when (this) {
            Taken -> takenInk
            Due -> brand.blueOnSurface
            Upcoming -> scheme.onSurfaceVariant
            Late, Missed, BackDated, Expired -> scheme.error
            Skipped -> scheme.outline
            Snoozed -> scheme.tertiary
        }
    }
}

/** The same badge, named by its rung rather than by a call-site label. */
@Composable
fun StatusBadge(variant: StatusVariant, modifier: Modifier = Modifier): Unit =
    StatusBadge(variant.label, variant.color(), modifier)
