package com.hefner.pillo.ui.medit

/**
 * Pure parse/validation helpers for the numeric editor fields.
 * A null result means "invalid input" — callers must surface it to the user
 * instead of silently coercing a fallback.
 */
object FormFields {

    /** Dose amount as a decimal (accepts '1.5' and '1,5'); must be > 0. */
    fun parseAmount(raw: String): Double? =
        raw.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }

    /** Interval length in days: whole number >= 1. */
    fun parseDays(raw: String): Int? = raw.trim().toIntOrNull()?.takeIf { it >= 1 }

    /** Stock / refill-threshold count: whole number >= 0. */
    fun parseCount(raw: String): Int? = raw.trim().toIntOrNull()?.takeIf { it >= 0 }

    /** Dose amount is optional in the UI; blank means the default one unit. */
    fun amountIsValid(raw: String): Boolean = raw.isBlank() || parseAmount(raw) != null
}
