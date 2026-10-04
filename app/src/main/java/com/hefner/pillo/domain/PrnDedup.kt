package com.hefner.pillo.domain

/**
 * Pure double-tap dedup rule for PRN (as-needed) self-logs.
 *
 * A PRN log has no scheduled slot, so the slot-based dedup guard in Repository
 * cannot see it. Two rapid taps of "Take (PRN)" would otherwise drain stock twice.
 */
object PrnDedup {

    /** Two PRN taps closer together than this are treated as one dose. */
    const val WINDOW_MILLIS = 60_000L

    /**
     * True when a PRN log for the same med was already recorded at [lastActionAtMillis]
     * within [windowMillis] of [actionAtMillis] (clock skew / negative deltas are
     * tolerated by comparing the absolute gap).
     */
    fun isDuplicate(
        lastActionAtMillis: Long?,
        actionAtMillis: Long,
        windowMillis: Long = WINDOW_MILLIS,
    ): Boolean {
        val last = lastActionAtMillis ?: return false
        return kotlin.math.abs(actionAtMillis - last) <= windowMillis
    }
}
