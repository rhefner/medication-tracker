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
