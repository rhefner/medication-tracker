package com.hefner.pillo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hefner.pillo.ui.theme.pilloBrand

/**
 * ux34 H2 (vs play-01/05/08): empty states now read like the reference hero
 * slides — a royal-blue gradient wash (same poster ramp as the ux33 alarm,
 * 0xFF16337E -> 0xFF2E5BE6) on a 28dp-radius card, a huge two-tone
 * UPPERCASE headline with one yellow emphasis word, the emoji icon in a pale
 * circular chip, and an optional full-width FilledTonalButton CTA.
 * Headline stacks on top (text-aligned) for the full-screen Pillo poster
 * energy; every headline word is uppercased so the whole surface reads as a
 * poster. TalkBack reads the hero as one line (headline + sub + CTA).
 */
@Composable
fun HeroEmptyState(
    emoji: String,
    headline: String,
    sub: String,
    emphasisWord: String? = null,
    ctaLabel: String? = null,
    onCta: (() -> Unit)? = null,
    // ux45 (vs play-01): the onboarding hero carries the reference's trust bar
    // ("No Sign-up | 100% Private") as a quiet caption under the CTA.
    trustLine: String? = null,
    // ux45: a quiet secondary action (e.g. the welcome hero's Dismiss) that must
    // NOT rival the primary CTA — rendered as a borderless text action.
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // ux35 F0: poster ramp comes from the shared brand tokens (ui/theme) — no
    // more per-file 0xFF literals.
    // ux36 issue 2 (vs play-02/05/08): the branch source is the BRAND, not the OS.
    // brand.isDark is resolved by PilloTheme from the user's themeMode, so a forced
    // "Light" on a dark-OS device (SettingsScreen.kt:165) can never draw the dark
    // wash over light surfaces — or the reverse. This is what makes the dark ramp's
    // >=AA contrast claim hold on both branches.
    val brand = pilloBrand()
    val wash = if (brand.isDark) {
        Brush.linearGradient(listOf(brand.deepNavy, brand.navy))
    } else {
        Brush.linearGradient(listOf(brand.navy, brand.blue))
    }
    val headlineInk = Color.White
    val emphasisInk = brand.yellow
    val subInk = if (brand.isDark) Color(0xFFC6CEDE) else Color.White.copy(alpha = 0.92f)
    val chipFill = Color.White.copy(alpha = 0.18f)

    // TalkBack reads the whole hero as one line, CTA included.
    val heroDescription = buildString {
        append(headline)
        append(". ")
        append(sub)
        if (ctaLabel != null) {
            append(". ")
            append(ctaLabel)
        }
    }
    val headlineText = buildAnnotatedString {
        headline.split(" ").forEachIndexed { index, word ->
            if (index > 0) append(" ")
            val emphasized = emphasisWord != null && word.equals(emphasisWord, ignoreCase = true)
            withStyle(SpanStyle(color = if (emphasized) emphasisInk else headlineInk)) {
                append(word.uppercase())
            }
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        // ux36 issue 6 (vs play-03/05): poster radius consumed from the ladder —
        // shapes.extraLarge (28dp) — so a Shapes edit moves hero and cards together.
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = Color.Unspecified),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(wash)
                .semantics { contentDescription = heroDescription }
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .background(chipFill, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(emoji, fontSize = 28.sp)
            }
            Text(
                headlineText,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.4.sp,
                modifier = Modifier.semantics { contentDescription = headline },
            )
            Text(
                sub,
                style = MaterialTheme.typography.bodyMedium,
                color = subInk,
            )
            if (ctaLabel != null && onCta != null) {
                Spacer(Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = onCta,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White.copy(alpha = 0.22f),
                        contentColor = Color.White,
                    ),
                ) {
                    Text(ctaLabel, fontWeight = FontWeight.Bold)
                }
            }
            if (secondaryLabel != null && onSecondary != null) {
                TextButton(
                    onClick = onSecondary,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                ) {
                    Text(secondaryLabel)
                }
            }
            if (trustLine != null) {
                Text(
                    trustLine,
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 0.6.sp,
                    color = subInk.copy(alpha = 0.85f),
                    // the trust bar is part of the hero's single TalkBack line
                    modifier = Modifier.semantics { contentDescription = trustLine },
                )
            }
        }
    }
}
