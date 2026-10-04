package com.hefner.pillo.ui.util

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MedicationLiquid
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Vaccine
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.ui.graphics.vector.ImageVector

/** Dose-form icons: pill shapes, shots, fluids, cups, etc. */
object MedIcons {

    data class Entry(val key: String, val label: String, val icon: ImageVector)

    val ALL = listOf(
        Entry("pill", "Pill", Icons.Filled.Medication),
        Entry("capsule", "Capsule", Icons.Filled.Medication),
        Entry("liquid", "Liquid", Icons.Filled.MedicationLiquid),
        Entry("shot", "Shot", Icons.Filled.Vaccine),
        Entry("drops", "Drops", Icons.Filled.Colorize),
        Entry("cup", "Dosing cup", Icons.Filled.Science),
        Entry("water", "Water", Icons.Filled.WaterDrop),
        Entry("inhaler", "Inhaler", Icons.Filled.Air),
        Entry("patch", "Patch", Icons.Filled.Healing),
    )

    private val byKey = ALL.associateBy { it.key }

    fun icon(key: String): ImageVector = byKey[key]?.icon ?: Icons.Filled.Medication

    fun label(key: String): String = byKey[key]?.label ?: "Pill"

    fun indexOf(key: String): Int = ALL.indexOfFirst { it.key == key }.coerceAtLeast(0)
}
