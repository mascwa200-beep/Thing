package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.BudgetState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetTest {

    @Test
    fun aFreeBudgetAllowsFreeCallsAndRefusesAnyCost() {
        val free = Budget(alertUsdPerDay = 0.0, stopUsdPerDay = 0.0)
        assertTrue(free.allows(0.0))
        assertFalse(free.allows(0.0001))
        assertEquals(BudgetState.OK, free.state)
    }

    @Test
    fun onAFreeBudgetAnyRecordedCostStopsSpending() {
        val free = Budget(0.0, 0.0)
        free.record(0.0)
        assertEquals(BudgetState.OK, free.state)
        assertEquals(0, free.paidCallsToday)
        free.record(0.0001)
        assertEquals(BudgetState.STOPPED, free.state)
        assertEquals(1, free.paidCallsToday)
        assertFalse(free.allows(0.0001))
    }

    @Test
    fun aPaidBudgetAlertsThenStops() {
        val paid = Budget(alertUsdPerDay = 5.0, stopUsdPerDay = 10.0, spentUsdToday = 4.99)
        assertEquals(BudgetState.OK, paid.state)
        paid.record(0.01)
        assertEquals(BudgetState.ALERT, paid.state)
        assertTrue(paid.allows(5.0))
        assertFalse(paid.allows(5.01))
        paid.record(5.0)
        assertEquals(BudgetState.STOPPED, paid.state)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aNegativeEstimateIsRefused() {
        Budget(0.0, 0.0).allows(-1.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aNegativeCostCannotBeRecorded() {
        Budget(5.0, 10.0).record(-1.0)
    }

    @Test
    fun theBudgetIsReadFromTheOwnersConfiguration() {
        val b = Budget.from(ConfigLoader.load("staging"))
        assertEquals(0.0, b.stopUsdPerDay, 0.0)
        assertEquals(BudgetState.OK, b.summary().state)
    }
}
