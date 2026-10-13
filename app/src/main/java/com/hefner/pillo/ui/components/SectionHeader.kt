package com.hefner.pillo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hefner.pillo.ui.theme.pilloBrand
import com.hefner.pillo.ui.theme.pilloHairline

/**
 * ux36 issue 3 (vs play-04/07): the ONE section-title grammar. Pillo's panels own
 * their titles with a small uppercase eyebrow + hairline; after ux35 the app had
 * grown four dialects (Meds eyebrow+hairline, Home/History bare titleSmall,
 * Settings labelMedium SemiBold). This is the ux35 MedsScreen reference treatment,
 * hoisted so a day bucket, a schedule bucket, a settings group, a history day
 * group and an editor card are all the same glyph.
 *
 * ux36 issue 1 (vs play-07's "Health Tracker" yellow headline on navy): when a
 * header carries a [value], that value is the screen's ONE yellow-emphasis moment
 * — label reads royal-blue, the number wears brand yellow. Every screen passing a
 * value does so once per composition, so "one yellow moment per screen" holds.
 */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    emphasisValue: Boolean = false,
) {
    Column(
        // ux38 issue 5 (3) (vs play-06/07): the header's own inset is what makes the
        // lattice legible - 8dp above plus the hairline and 2dp below, so a header's
        // panel sits closer to it than the next panel sits to this one.
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.primary,
            )
            if (value != null) {
                Text(
                    value,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    // ux36 issue 1 (vs play-07): yellowOnSurface, not the poster
                    // yellow — the poster's pale cream is for navy and is unreadable
                    // on a plain surface.
                    color = if (emphasisValue) pilloBrand().yellowOnSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // ux38 issue 5 (2) (vs play-03/08): one hairline token for every rule.
        HorizontalDivider(color = pilloHairline())
    }
}
