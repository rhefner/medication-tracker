package com.hefner.pillo

import com.hefner.pillo.domain.PrnDedup
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrnDedupTest {

    private val t0 = 1_700_000_000_000L

    @Test
    fun `second PRN tap inside the window is a duplicate`() {
        assertTrue(PrnDedup.isDuplicate(t0, t0 + 15_000L))
        assertTrue(PrnDedup.isDuplicate(t0, t0 + PrnDedup.WINDOW_MILLIS))
    }

    @Test
    fun `PRN tap after the window is a new dose`() {
        assertFalse(PrnDedup.isDuplicate(t0, t0 + PrnDedup.WINDOW_MILLIS + 1_000L))
        assertFalse(PrnDedup.isDuplicate(t0, t0 + 10 * 60_000L))
    }

    @Test
    fun `no previous log is never a duplicate`() {
        assertFalse(PrnDedup.isDuplicate(null, t0))
    }

    @Test
    fun `clock skew in either direction inside the window dedups`() {
        // A tap logged with a slightly BEHIND device clock still dedups.
        assertTrue(PrnDedup.isDuplicate(t0, t0 - 30_000L))
        assertFalse(PrnDedup.isDuplicate(t0, t0 - 5 * 60_000L))
    }
}
