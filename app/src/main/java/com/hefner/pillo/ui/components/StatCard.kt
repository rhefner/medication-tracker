package com.hefner.pillo.ui.components

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * ux26 A1: shared adherence/streak stat card, used on Home (summary card, with the
 * Today ring beside it) and on History (standalone). Identical labels and count-up
 * on both screens (percent tween 800, streak tween 600) and ONE tint rule:
 * a 7+ day streak tints the card primaryContainer, otherwise surface (default).
 */
@Composable
fun StatCard(
    percent: Int,
    streak: Int,
    modifier: Modifier = Modifier,
    leading: (@Composable RowScope.() -> Unit)? = null,
    ring: (@Composable () -> Unit)? = null,
) {
    val shownPercent by animateIntAsState(
        targetValue = percent,
        animationSpec = tween(800),
        label = "statCardPercent",
    )
    val shownStreak by animateIntAsState(
        targetValue = streak,
        animationSpec = tween(600),
        label = "statCardStreak",
    )
    val tinted = streak >= 7
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (tinted) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
            contentColor = if (tinted) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (leading != null) {
                leading()
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Adherence", style = MaterialTheme.typography.labelMedium)
                Text(
                    "$shownPercent%",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
            ) {
                Text("Current streak", style = MaterialTheme.typography.labelMedium)
                Text(
                    "🔥 $shownStreak days",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            if (ring != null) {
                ring()
            }
        }
    }
}
