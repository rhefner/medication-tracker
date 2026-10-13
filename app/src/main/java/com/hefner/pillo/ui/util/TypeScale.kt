package com.hefner.pillo.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * ux38 issue 5 (4) (vs play-07): the app's row TEXT was already `sp`, which scales —
 * but its row MIN-HEIGHTS were fixed dp literals, so OS font scale 1.3+ yields a
 * two-line dose row that overflows the panel ux37 built. A `dp` floor cannot know the
 * type scale, so the shared rows ask for it: [pilloRowMinHeight] keeps play-07's 56dp
 * reference as the floor at scale 1.0 and lets it rise with the device, so a big-font
 * row grows instead of clipping.
 */
@Composable
fun pilloRowMinHeight(referenceDp: Dp = 56.dp): Dp {
    // LocalDensity is the only density the row is measured against; fontScale is the
    // type scale the OS setting publishes, so it is read directly rather than derived.
    val scale = LocalDensity.current.fontScale
    return (referenceDp.value * (1f + (scale - 1f).coerceAtLeast(0f) * 0.85f)).dp
}
