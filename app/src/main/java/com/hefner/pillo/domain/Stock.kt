package com.hefner.pillo.domain

import kotlin.math.ceil

/**
 * Pure pill-stock logic. stockCount is Int; -1 (or tracking disabled) means "unmanaged".
 */
object StockLogic {

    /** Extracts the first number from a dose-amount string: "1"→1.0, "1.5"→1.5,
     *  "2 tablets"→2.0, "0,5"→0.5, ""→1.0 (one unit is the safe default). */
    fun parseDoseUnits(amount: String): Double {
        val m = Regex("^[^0-9]*([0-9]+([.,][0-9]+)?)").find(amount.trim()) ?: return 1.0
        return m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 1.0
    }

    /** Stock after taking one dose: decrements by ceil(units), floors at 0.
     *  When tracking is disabled the value is returned unchanged. */
    fun decrementOnTaken(enabled: Boolean, amount: String, stock: Int): Int {
        if (!enabled) return stock
        val units = ceil(parseDoseUnits(amount)).toInt().coerceAtLeast(1)
        return (stock - units).coerceAtLeast(0)
    }

    /** Refill banner condition: tracking on, sane threshold, and stock at/below it. */
    fun needsRefill(enabled: Boolean, stock: Int, threshold: Int): Boolean =
        enabled && threshold >= 0 && stock in 0..threshold
}
