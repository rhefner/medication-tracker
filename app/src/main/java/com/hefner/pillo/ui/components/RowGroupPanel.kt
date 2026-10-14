package com.hefner.pillo.ui.components
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import com.hefner.pillo.ui.theme.panel
import com.hefner.pillo.ui.theme.pilloHairline
import com.hefner.pillo.ui.theme.pilloRowInset
import com.hefner.pillo.ui.util.pilloRowMinHeight

/**
 * ux36 issue 2 built this for MedsScreen only; ux37 issue 0 hoists it so EVERY
 * list is one rounded panel with hairline-divided rows instead of a stack of 20dp
 * islands: Home's day buckets and PRN block, History's day groups, Calendar's
 * selected-day slots, Settings' preference rows.
 *
 * Pillo's tracker lists (play-07) and the record panel (play-04) are single panels
 * whose rows are separated by light dividers — no gaps, no per-row card. So this is
 * a `Surface` (no elevation) carrying row CONTENT (never a whole Card row), with a
 * hairline between adjacent rows and none above the first or below the last, so the
 * panel edge stays clean.
 *
 * Surface rather than Card so a per-row `containerColor` (Home's DUE/MISSED wash)
 * can own its own fill inside the panel without the card's own elevation/tint
 * layers fighting it.
 *
 * ux38 issue 5 (vs play-07): the panel sits on its OWN ladder rung — `shapes.panel`
 * (24dp) — while the app's 17 bare `Card(` sites keep the card rung (20dp). ux39 issue
 * 4 gives both rungs named owners (`PilloRadius.panel` / `.card`) so neither is the
 * word `medium`/`large` that happens to resolve there today.
 *
 * ux38 issue 5 (vs play-03/07/08): the hairline is `pilloHairline()`, not
 * `outlineVariant`. play-03/07/08 measure their dividers in the near-white #EEF0F3
 * family; outlineVariant is a tonal grey that washes out against ux36's brand-navy
 * dark canvas. Same token drives [SectionHeader]'s rule.
 *
 * ux38 issue 0 (vs play-07): play-07's list vocabulary is chevron-on-row navigation
 * — icon + name + meta + a grey chevron near the right edge, and the row IS the
 * affordance. So a row carrying an `onClick` renders inside a real row target with a
 * trailing chevron; a row without one (the AddRow, Settings' own already-clickable
 * rows) is plain content, unchanged. Child buttons hit-test first, so a row tap
 * never swallows a Take/Skip/Edit.
 *
 * Rows arrive as (modifier, onClick, content) rather than a slot because the hairline
 * has to sit BETWEEN them and a slot can't know its own position — this keeps each
 * row's own modifier (animateItem, fillMaxWidth) intact, which is how ux35 F4's row
 * motion survives paneling. Compose 1.7.6 has no `item(modifier =)` overload, so
 * animateItem rides the row's own content modifier.
 */
data class PanelRow(
    /** The row's own modifier — `Modifier.animateItem()` rides here. */
    val modifier: Modifier = Modifier,
    /** Row-level target. Null = plain content, no chevron (already-clickable rows). */
    val onClick: (() -> Unit)? = null,
    /**
     * ux47: optional full-row background (state tint). Painted on the WHOLE row
     * strip — chevron reserve included — so a tinted row cannot read as clipped
     * where the content Box hands off to the affordance column (vision finding,
     * runs/ux46/00-home.png). Null keeps the plain surface.
     */
    val background: Color? = null,
    val content: @Composable () -> Unit,
)

/** Convenience for the common "plain content row" case. */
fun panelRow(modifier: Modifier = Modifier, content: @Composable () -> Unit): PanelRow =
    PanelRow(modifier = modifier, onClick = null, content = content)

@Composable
fun RowGroupPanel(
    rows: List<PanelRow>,
    modifier: Modifier = Modifier,
) {
    if (rows.isEmpty()) return
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.panel,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.panel)) {
            rows.forEachIndexed { index, row ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = pilloRowInset()),
                        color = pilloHairline(),
                    )
                }
                val target = row.onClick
                val rowBackground = row.background?.let { tint ->
                    // ux58: a bare background rect squared off the panel's rounded
                    // ends (runs/ux58 zoom: top corners 0-1px vs rounded bottom).
                    // Shape the tint per position: first row gets the top radii,
                    // last row the bottom, lone row the full panel radius (24dp,
                    // PilloRadius.panel); interior rows stay square behind the
                    // dividers. PilloRadius.panel lives in ui.theme.
                    val p = com.hefner.pillo.ui.theme.PilloRadius
                    val shape = when {
                        rows.size == 1 -> RoundedCornerShape(p.panel)
                        index == 0 -> RoundedCornerShape(
                            topStart = p.panel, topEnd = p.panel,
                        )
                        index == rows.size - 1 -> RoundedCornerShape(
                            bottomStart = p.panel, bottomEnd = p.panel,
                        )
                        else -> RectangleShape
                    }
                    Modifier.background(tint, shape)
                } ?: Modifier
                if (target == null) {
                    Box(modifier = rowBackground.then(row.modifier).fillMaxWidth()) { row.content() }
                } else {
                    // play-07's row anatomy: the 56-72dp strip IS the target, with a
                    // quiet chevron at the panel's right edge. The content keeps its
                    // own padding so nothing about the row's anatomy moved.
                    Box(modifier = rowBackground.then(row.modifier).fillMaxWidth().clickable(onClick = target)) {
                        Row(
                            // ux38 issue 5 (4) (vs play-07): 56dp is the reference's
                            // row size AT 1.0; the floor has to rise with OS font scale
                            // or a two-line dose row clips inside this very panel.
                            modifier = Modifier.fillMaxWidth().heightIn(min = pilloRowMinHeight()),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(modifier = Modifier.weight(1f, fill = false)) { row.content() }
                            // ux39 issue 2 (2) (vs play-07): the destination column is
                            // RESERVED, not grabbed. This file already owns the rule —
                            // the no-chevron path gets a Spacer before the same 14dp
                            // inset — but the chevron path skipped it, so content and
                            // the 20dp glyph competed for the same pixels and the row's
                            // text could slide under its own affordance. One rule, both
                            // paths: the chevron gets its 10dp before it.
                            Spacer(Modifier.width(10.dp))
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = pilloRowInset()).size(20.dp),
                            )
                        }
                    }
                }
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
 *
 * ux38 issue 5: no `onClick` overload exists here on purpose — a control strip is
 * not a destination, and a chevron would promise navigation this surface cannot do.
 */
@Composable
fun PanelStrip(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.panel,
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
            // ux38 issue 5 (4): grows with font scale, same rule as the row targets.
            .heightIn(min = pilloRowMinHeight())
            .clickable(onClick = onClick)
            .padding(horizontal = pilloRowInset(), vertical = 10.dp),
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
