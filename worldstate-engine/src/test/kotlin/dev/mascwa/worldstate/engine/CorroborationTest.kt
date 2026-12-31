package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CorroborationTest {

    private fun s(tier: String, independent: Boolean = true, opinion: Boolean = false) = Corroborate.Source(tier, independent, opinion)

    // §9.4's table, row by row.
    @Test
    fun theOutcomeFollowsTheTable() {
        assertEquals(Corroboration.PUBLISH, Corroborate.outcome(listOf(s("TIER_1"))))
        assertEquals(Corroboration.PUBLISH, Corroborate.outcome(listOf(s("PRIMARY"))))
        assertEquals(Corroboration.PUBLISH, Corroborate.outcome(listOf(s("TIER_2"), s("TIER_2"))))
        assertEquals(Corroboration.UNCONFIRMED, Corroborate.outcome(listOf(s("TIER_2"))))
        assertEquals(Corroboration.UNCONFIRMED, Corroborate.outcome(listOf(s("TIER_2"), s("TIER_3"))))
        assertEquals(Corroboration.UNCONFIRMED, Corroborate.outcome(listOf(s("TIER_3"), s("TIER_3"))))
        assertEquals(Corroboration.HOLD, Corroborate.outcome(listOf(s("TIER_3"))))
        assertEquals(Corroboration.HOLD, Corroborate.outcome(emptyList()))
    }

    // Copies are not independent, and opinion is never a source of fact.
    @Test
    fun onlyIndependentReportingCounts() {
        assertEquals(Corroboration.HOLD, Corroborate.outcome(listOf(s("TIER_3"), s("TIER_3", independent = false))))
        assertEquals(Corroboration.UNCONFIRMED, Corroborate.outcome(listOf(s("TIER_2"), s("TIER_2", independent = false))))
        assertEquals(Corroboration.HOLD, Corroborate.outcome(listOf(s("TIER_1", opinion = true), s("TIER_3"))))
    }

    @Test
    fun bigClaimsNeedTwoIndependentSourcesOneOfThemStrong() {
        assertTrue(Corroborate.carriesBigClaims(listOf(s("TIER_1"), s("TIER_3"))))
        assertFalse(Corroborate.carriesBigClaims(listOf(s("TIER_1"))))
        assertFalse(Corroborate.carriesBigClaims(listOf(s("TIER_2"), s("TIER_2"))))
        assertFalse(Corroborate.carriesBigClaims(listOf(s("TIER_1"), s("TIER_3", independent = false))))
        assertEquals(PlotRole.ESCALATION, Corroborate.lowerRole(PlotRole.TURNING_POINT, null))
        assertEquals(PlotRole.FALLOUT, Corroborate.lowerRole(PlotRole.TURNING_POINT, PlotRole.FALLOUT))
        assertEquals(PlotRole.ESCALATION, Corroborate.lowerRole(PlotRole.TURNING_POINT, PlotRole.TURNING_POINT))
        assertEquals(PlotRole.REVERSAL, Corroborate.lowerRole(PlotRole.REVERSAL, null))
        assertEquals(Magnitude.WAVE, Corroborate.lowerMagnitude(Magnitude.TECTONIC))
        assertEquals(Magnitude.RIPPLE, Corroborate.lowerMagnitude(Magnitude.RIPPLE))
    }
}
