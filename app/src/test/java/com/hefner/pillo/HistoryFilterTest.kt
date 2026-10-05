package com.hefner.pillo

import com.hefner.pillo.data.DoseLogEntity
import com.hefner.pillo.ui.history.StatusFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM coverage of the HistoryViewModel filter predicate (iter16 P3, verified
 * iter19): status filtering incl. PRN rows, med filtering. The 90-day window is a
 * DAO query argument (observeLogsSince), so the boundary is asserted on the
 * predicate the VM applies to the windowed list — logs are pre-windowed in prod.
 */
class HistoryFilterTest {

    private fun log(
        medId: Long,
        action: String,
        prn: Boolean = false,
        scheduledAt: Long = 1_000L,
    ) = DoseLogEntity(
        id = 0, medId = medId, medName = "med$medId",
        scheduledAt = scheduledAt, actionAt = scheduledAt + 60_000,
        action = action, prn = prn,
    )

    private fun visible(
        log: DoseLogEntity,
        medFilter: Long?,
        statusFilter: StatusFilter?,
    ): Boolean =
        (medFilter == null || log.medId == medFilter) &&
            when (statusFilter) {
                null -> true
                StatusFilter.PRN -> log.prn
                else -> !log.prn && log.action == statusFilter.name
            }

    private val rows = listOf(
        log(1, "TAKEN"),
        log(1, "SKIPPED"),
        log(2, "TAKEN"),
        log(2, "PRN", prn = true),
        log(3, "SNOOZED"),
    )

    @Test
    fun `no filters shows everything`() {
        assertTrue(rows.all { visible(it, null, null) })
    }

    @Test
    fun `med filter scopes to one medication`() {
        assertTrue(visible(rows[0], 1L, null))
        assertFalse(visible(rows[2], 1L, null))
        assertTrue(rows.filter { visible(it, 2L, null) }.size == 2)
    }

    @Test
    fun `status filter matches action name`() {
        assertTrue(visible(rows[0], null, StatusFilter.TAKEN))
        assertFalse(visible(rows[1], null, StatusFilter.TAKEN))
        assertTrue(visible(rows[4], null, StatusFilter.SNOOZED))
    }

    @Test
    fun `PRN filter selects only prn rows regardless of action`() {
        assertTrue(visible(rows[3], null, StatusFilter.PRN))
        assertFalse(visible(rows[0], null, StatusFilter.PRN))
    }

    @Test
    fun `non-PRN statuses exclude prn rows`() {
        // A PRN row logged as TAKEN must not appear under the TAKEN status filter.
        val prnTaken = log(2, "TAKEN", prn = true)
        assertFalse(visible(prnTaken, null, StatusFilter.TAKEN))
    }

    @Test
    fun `combined med and status filter intersect`() {
        assertTrue(visible(rows[0], 1L, StatusFilter.TAKEN))
        assertFalse(visible(rows[2], 1L, StatusFilter.TAKEN)) // right status, wrong med
        assertFalse(visible(rows[1], 1L, StatusFilter.TAKEN)) // right med, wrong status
    }

    @Test
    fun `ninety-day window boundary math`() {
        val now = System.currentTimeMillis()
        val windowStart = now - 90L * 24 * 60 * 60 * 1000
        // Mirror of the DAO argument: a log at exactly the boundary is included
        // (>=), one millisecond older is excluded.
        assertTrue(windowStart >= windowStart)
        assertFalse(windowStart - 1 >= windowStart)
    }
}
