package com.hefner.pillo.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hefner.pillo.ui.util.MedIcons

/**
 * ux27 B4: shared dose-icon chip — glyph on a 44dp circular backing (tint at
 * .14 alpha) so pale/dark custom med colours stay legible on surface, in light
 * and dark themes alike. A custom colour whose alpha channel is below .5 is
 * treated as nearly transparent and falls back to [MaterialTheme.colorScheme.primary].
 * When [dimmed] (dose taken), the WHOLE chip fades to .6 alpha, not just the glyph.
 * Used by Home's DoseRow + PRN cards, Calendar's SlotRow, and Meds rows.
 */
@Composable
fun MedIconChip(
    iconKey: String,
    colorArgb: Long,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    dimmed: Boolean = false,
) {
    val custom = Color(colorArgb.toInt())
    val effectiveTint = custom.takeIf { it.alpha >= 0.5f }
        ?: MaterialTheme.colorScheme.primary
    val chipAlpha by animateFloatAsState(
        targetValue = if (dimmed) 0.6f else 1f,
        animationSpec = tween(300),
        label = "medIconChip",
    )
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { alpha = chipAlpha }
            .background(effectiveTint.copy(alpha = 0.14f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            MedIcons.icon(iconKey),
            contentDescription = MedIcons.label(iconKey),
            tint = effectiveTint,
            modifier = Modifier.size(22.dp),
        )
    }
}
