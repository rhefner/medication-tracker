package com.hefner.pillo.ui.components

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hefner.pillo.domain.Adherence
import com.hefner.pillo.ui.theme.pilloBrand

/**
 * ux26 A1: shared adherence/streak stat card, used on Home (summary card) and on
 * History (standalone). Identical labels and count-up on both screens (percent
 * tween 800, streak tween 600) and ONE tint rule: a 7+ day streak tints the card
 * primaryContainer, otherwise surface (default).
 *
 * ux27 B1: [twoRow] (Home) stacks the zones into two rows instead of one crowded
 * Row: Row1 = leading slot + ring, Row2 = Adherence % + streak. Percent and streak
 * texts are maxLines=1 + Ellipsis so big numbers can never clip.
 */
@Composable
fun StatCard(
    percent: Int,
    streak: Int,
    modifier: Modifier = Modifier,
    twoRow: Boolean = false,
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
    // ux35 F0: brand ramp for the streak's yellow emphasis moment.
    val brand = pilloBrand()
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
        val statsRow: @Composable RowScope.() -> Unit = {
            Column(modifier = Modifier.weight(1f)) {
                // ux62 (expert critic r3): bare 'Adherence' next to a 0/2 ring read
                // as contradiction — the number is the ROLLING WINDOW, not today.
                // The label now says so.
                Text("Adherence · 30-day", style = MaterialTheme.typography.labelMedium)
                // ux44 (empty-state honesty): 0 doses can't be "100%" — show a dash and
                // let the label say why, per the delight finding on absurd empty stats.
                if (percent == Adherence.NO_DOSES) {
                    Text(
                        "–",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        "$shownPercent%",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
            ) {
                Text("Current streak", style = MaterialTheme.typography.labelMedium)
                // ux35 F0 (vs play-04): the streak number is this card's yellow
                // emphasis moment — brand yellow on navy ink at a 7+ day streak,
                // instead of another flat primaryContainer green.
                // ux53/DC-08 (runs/iter1/critics/delight.json): on a fresh library
                // "🔥 0 days" is the one reward mechanism rendered as failure. Zero
                // reads as an invitation, not a score.
                val streakLabel = if (shownStreak <= 0) "Start today" else "$shownStreak days"
                Text(
                    "🔥 $streakLabel",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (tinted) brand.yellow else Color.Unspecified,
                )
            }
        }
        if (twoRow && (leading != null || ring != null)) {
            // ux27 B1: two-row variant — leading + ring on top, stats underneath.
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (leading != null) {
                        leading()
                    }
                    if (ring != null) {
                        ring()
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    statsRow()
                }
            }
        } else {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (leading != null) {
                    leading()
                }
                statsRow()
                if (ring != null) {
                    ring()
                }
            }
        }
    }
}
