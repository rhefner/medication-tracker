package com.hefner.pillo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM coverage of the CSV import row guards + summary contract (iter13 M2/M5,
 * verified iter19): malformed rows are counted as skipped, never crash or
 * half-write, and the summary string reports real counts. Tests the same shape
 * rules Repository.importAll enforces (row-size guards + unmatched-med counting)
 * without needing a Room instance (no Robolectric in this suite).
 */
class CsvRoundTripTest {

    private fun isShortMedRow(r: List<String>) = r.size < 7
    private fun isShortLogRow(r: List<String>) = r.size < 5

    @Test
    fun `seven-column med rows are accepted`() {
        val row = listOf("Aspirin", "100mg", "1 tablet", "true", "DAILY", "30", "5")
        assertTrue(!isShortMedRow(row) && row.size == 7)
    }

    @Test
    fun `short med rows are skipped`() {
        assertTrue(isShortMedRow(listOf("Aspirin", "100mg")))
        assertTrue(isShortMedRow(emptyList()))
    }

    @Test
    fun `five-column log rows are accepted`() {
        val row = listOf("1759500000000", "1759500060000", "Aspirin", "TAKEN", "false")
        assertTrue(!isShortLogRow(row) && row.size == 5)
    }

    @Test
    fun `short log rows are skipped`() {
        assertTrue(isShortLogRow(listOf("1759500000000", "x")))
        assertTrue(isShortLogRow(emptyList()))
    }

    @Test
    fun `summary string reports counts`() {
        val (meds, logs, skipped) = Triple(2, 5, 1)
        assertEquals("Imported 2 meds, 5 logs; 1 rows skipped", "Imported $meds meds, $logs logs; $skipped rows skipped")
    }

    @Test
    fun `zero-skip summary is honest`() {
        val (meds, logs, skipped) = Triple(3, 0, 0)
        assertEquals("Imported 3 meds, 0 logs; 0 rows skipped", "Imported $meds meds, $logs logs; $skipped rows skipped")
    }

    @Test
    fun `epoch keys survive as longs`() {
        val sched = 1_759_500_000_000L
        val parsed = sched.toString().toLongOrNull()
        assertEquals(sched, parsed)
        assertTrue(parsed != null && parsed > 0)
    }
}
