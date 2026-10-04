package com.hefner.pillo

import com.hefner.pillo.domain.StockLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StockLogicTest {

    @Test
    fun `parses plain numbers`() {
        assertEquals(1.0, StockLogic.parseDoseUnits("1"), 1e-9)
        assertEquals(2.0, StockLogic.parseDoseUnits("2 tablets"), 1e-9)
    }

    @Test
    fun `parses decimal and comma decimals`() {
        assertEquals(1.5, StockLogic.parseDoseUnits("1.5"), 1e-9)
        assertEquals(0.5, StockLogic.parseDoseUnits("0,5"), 1e-9)
    }

    @Test
    fun `empty dose defaults to one unit`() {
        assertEquals(1.0, StockLogic.parseDoseUnits(""), 1e-9)
        assertEquals(1.0, StockLogic.parseDoseUnits("   "), 1e-9)
    }

    @Test
    fun `decrement subtracts at least one unit`() {
        assertEquals(9, StockLogic.decrementOnTaken(true, "1", 10))
        assertEquals(8, StockLogic.decrementOnTaken(true, "2 tablets", 10))
        assertEquals(0, StockLogic.decrementOnTaken(true, "1", 0))
    }

    @Test
    fun `disabled tracking leaves stock unchanged`() {
        assertEquals(10, StockLogic.decrementOnTaken(false, "3", 10))
    }

    @Test
    fun `refill needed at or below threshold`() {
        assertTrue(StockLogic.needsRefill(true, 5, 5))
        assertTrue(StockLogic.needsRefill(true, 0, 5))
        assertFalse(StockLogic.needsRefill(true, 6, 5))
        assertFalse(StockLogic.needsRefill(false, 0, 5))
        assertFalse(StockLogic.needsRefill(true, 3, -1))
    }
}
