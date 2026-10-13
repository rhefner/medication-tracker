package com.hefner.pillo.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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

/**
 * ux39 issue 2 (3) (vs play-07): ux38 shipped the row MIN-HEIGHT rule and left the
 * ORDERED TYPE half of it unshipped — `scaledFontSize` appears nowhere in app/src, so
 * OS font scale 1.3 raised the box and never touched the glyphs, which is the exact
 * clip that comment promised to fix. A dp floor that grows cannot substitute for type
 * that does: a two-line dose row inside a panel still has to fit its own text.
 *
 * The primitive mirrors [pilloRowMinHeight]'s rule (grow with the device, never
 * shrink below the reference) so the row's box and its type scale from one number.
 */
/** play-07's declared type references, exposed so the ladder is a tested number. */
const val PILLO_REFERENCE_LABEL_SP = 15f
const val PILLO_REFERENCE_META_SP = 13f
const val PILLO_REFERENCE_VALUE_SP = 14f

@Composable
fun pilloScaledSp(referenceSp: Float): TextUnit {
    val scale = LocalDensity.current.fontScale
    // The floor is the reference: type grows with the OS, it does not trade size for
    // room. 1.3 -> 1.3 * reference, so 14sp of meta is 18sp on a big-type device and
    // the row's own min-height rises with it.
    val factor = 1f + (scale - 1f).coerceAtLeast(0f)
    return (referenceSp * factor).sp
}

/** play-07's dose NAME rung: row labels at 15sp, scaling. */
@Composable
fun pilloRowLabel(): TextUnit = pilloScaledSp(PILLO_REFERENCE_LABEL_SP)

/** play-07's one-short-meta rung: row meta at 13sp, scaling. */
@Composable
fun pilloRowMeta(): TextUnit = pilloScaledSp(PILLO_REFERENCE_META_SP)

/** The value/time rung a row's clock line sits on: 14sp, scaling. */
@Composable
fun pilloRowValue(): TextUnit = pilloScaledSp(PILLO_REFERENCE_VALUE_SP)
