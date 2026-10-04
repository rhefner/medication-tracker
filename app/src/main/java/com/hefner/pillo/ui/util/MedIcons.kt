package com.hefner.pillo.ui.util

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom-drawn dose-form icons (line art, 24dp viewport, tinted by the med color).
 */
object MedIcons {

    data class Entry(val key: String, val label: String, val icon: ImageVector)

    private const val W = 1.8f

    private fun build(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(
            stroke = SolidColor(Color(0xFF000000)),
            strokeLineWidth = W,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathFillType = PathFillType.NonZero,
            pathBuilder = block,
        ).build()

    private val TabletIcon = build("pill_tablet") {
        // Round tablet with a score line.
        moveTo(12f, 4f)
        arcTo(8f, 8f, 0f, true, true, 12f, 20f)
        arcTo(8f, 8f, 0f, true, true, 12f, 4f)
        close()
        moveTo(12f, 8f)
        lineTo(12f, 16f)
    }

    private val CapsuleIcon = build("pill_capsule") {
        // Diagonal capsule with a divide line.
        moveTo(8.48f, 19.48f)
        lineTo(19.48f, 8.48f)
        arcTo(2.8f, 2.8f, 0f, true, true, 15.52f, 4.52f)
        lineTo(4.52f, 15.52f)
        arcTo(2.8f, 2.8f, 0f, true, true, 8.48f, 19.48f)
        close()
        moveTo(13.98f, 13.98f)
        lineTo(10.02f, 10.02f)
    }

    private val BottleIcon = build("med_liquid") {
        // Bottle with cap and fill line.
        moveTo(9f, 3f)
        lineTo(15f, 3f)
        lineTo(15f, 6f)
        lineTo(9f, 6f)
        close()
        moveTo(8.5f, 6f)
        lineTo(15.5f, 6f)
        lineTo(15.5f, 21f)
        lineTo(8.5f, 21f)
        close()
        moveTo(8.5f, 14f)
        lineTo(15.5f, 14f)
    }

    private val SyringeIcon = build("med_shot") {
        // Syringe: barrel, plunger, needle.
        moveTo(14.5f, 4.5f)
        lineTo(19.5f, 9.5f)
        lineTo(11f, 18f)
        lineTo(6f, 13f)
        close()
        moveTo(17f, 7f)
        lineTo(20.5f, 3.5f)
        moveTo(6f, 13f)
        lineTo(2.5f, 16.5f)
        moveTo(10.5f, 8.5f)
        lineTo(15.5f, 13.5f)
    }

    private val DropletIcon = build("med_drops") {
        moveTo(12f, 3f)
        curveTo(9f, 7f, 6f, 10.5f, 6f, 13.5f)
        curveTo(6f, 17.1f, 8.7f, 20f, 12f, 20f)
        curveTo(15.3f, 20f, 18f, 17.1f, 18f, 13.5f)
        curveTo(18f, 10.5f, 15f, 7f, 12f, 3f)
        close()
    }

    private val CupIcon = build("med_cup") {
        // Tapered dosing cup with liquid line.
        moveTo(6.5f, 3f)
        lineTo(17.5f, 3f)
        lineTo(16.2f, 21f)
        lineTo(7.8f, 21f)
        close()
        moveTo(7.15f, 12f)
        lineTo(16.85f, 12f)
    }

    private val GlassIcon = build("med_water") {
        // Glass of water.
        moveTo(6f, 3f)
        lineTo(18f, 3f)
        lineTo(16.5f, 21f)
        lineTo(7.5f, 21f)
        close()
        moveTo(6.8f, 9f)
        lineTo(17.2f, 9f)
    }

    private val InhalerIcon = build("med_inhaler") {
        // Canister with mouthpiece.
        moveTo(6f, 9f)
        lineTo(12f, 9f)
        lineTo(12f, 21f)
        lineTo(6f, 21f)
        close()
        moveTo(6f, 9f)
        lineTo(6f, 6f)
        lineTo(12f, 6f)
        lineTo(12f, 9f)
        moveTo(12f, 11f)
        lineTo(17f, 11f)
        arcTo(1f, 1f, 0f, false, true, 18f, 12f)
        lineTo(18f, 14f)
        arcTo(1f, 1f, 0f, false, true, 17f, 15f)
        lineTo(12f, 15f)
    }

    private val PatchIcon = build("med_patch") {
        // Rounded patch with a cross.
        moveTo(7f, 4f)
        lineTo(17f, 4f)
        arcTo(2f, 2f, 0f, false, true, 19f, 6f)
        lineTo(19f, 18f)
        arcTo(2f, 2f, 0f, false, true, 17f, 20f)
        lineTo(7f, 20f)
        arcTo(2f, 2f, 0f, false, true, 5f, 18f)
        lineTo(5f, 6f)
        arcTo(2f, 2f, 0f, false, true, 7f, 4f)
        close()
        moveTo(12f, 8f)
        lineTo(12f, 16f)
        moveTo(8f, 12f)
        lineTo(16f, 12f)
    }

    val ALL = listOf(
        Entry("pill", "Pill", TabletIcon),
        Entry("capsule", "Capsule", CapsuleIcon),
        Entry("liquid", "Liquid", BottleIcon),
        Entry("shot", "Shot", SyringeIcon),
        Entry("drops", "Drops", DropletIcon),
        Entry("cup", "Dosing cup", CupIcon),
        Entry("water", "Water", GlassIcon),
        Entry("inhaler", "Inhaler", InhalerIcon),
        Entry("patch", "Patch", PatchIcon),
    )

    private val byKey = ALL.associateBy { it.key }

    fun icon(key: String): ImageVector = byKey[key]?.icon ?: TabletIcon

    fun label(key: String): String = byKey[key]?.label ?: "Pill"
}
