package com.hefner.pillo.ui.components

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hefner.pillo.ui.home.rememberMotionReduced
import com.hefner.pillo.ui.theme.panel
import com.hefner.pillo.ui.theme.pilloGroupGap
import com.hefner.pillo.ui.theme.pilloHairline
import com.hefner.pillo.ui.theme.pilloRowInset

/**
 * ux38 issue 1 (vs play-04/07): what a list draws while its FIRST emission is still
 * in flight. Home, History and Meds each gate their empty hero on `!loading` and
 * then render the poster anyway during a cold start, so the first frame claims
 * "Nothing scheduled" / "Doses you take land here, day by day" about data that may
 * well exist. play-04's rule is that a browse surface is populated or silent, never
 * apologetic — a skeleton is the silent option.
 *
 * 2-3 rows in the panel's own shape (so real rows land without re-layout), a 280ms
 * shimmer gate that [rememberMotionReduced] flattens to a static tone (the ux35 gate
 * reused, not a new motion), and no new hue: the tone is one alpha off [pilloHairline].
 */
@Composable
fun SkeletonPanel(rows: Int = 3, modifier: Modifier = Modifier) {
    val reduced = rememberMotionReduced()
    val transition = rememberInfiniteTransition(label = "skeleton")
    val phase by transition.animateFloat(
        initialValue = if (reduced) 0.5f else 0f,
        targetValue = if (reduced) 0.5f else 1f,
        animationSpec = infiniteRepeatable(tween(if (reduced) 0 else 280)),
        label = "skeletonPhase",
    )
    val base = pilloHairline()
    val tone = base.copy(alpha = if (reduced) 0.45f else 0.30f + 0.30f * phase)
    Surface(
        modifier = modifier.fillMaxWidth(),
        // ux39 issue 4 (2): the skeleton is the panel's own placeholder, so it takes
        // the panel rung and the panel's own rhythm — no 14dp of its own, which is why
        // the lattice had three dialects and this file was one of them.
        shape = MaterialTheme.shapes.panel,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(pilloRowInset()),
            verticalArrangement = Arrangement.spacedBy(pilloGroupGap()),
        ) {
            repeat(rows) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(40.dp).background(tone, CircleShape))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(Modifier.fillMaxWidth(0.45f).height(11.dp).background(tone, CircleShape))
                        Box(Modifier.fillMaxWidth(0.7f).height(9.dp).background(tone, CircleShape))
                    }
                }
            }
        }
    }
}
