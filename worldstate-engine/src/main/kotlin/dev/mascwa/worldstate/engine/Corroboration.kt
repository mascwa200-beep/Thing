package dev.mascwa.worldstate.engine

/** What §9.4 lets a story do with the sources it has. */
enum class Corroboration { PUBLISH, UNCONFIRMED, HOLD }

/**
 * Source tiers and corroboration (§9.4).
 *
 * | Sources (independent, opinion never counted) | Outcome |
 * |---|---|
 * | at least one Tier 1 or primary, or at least two Tier 2 | publish |
 * | exactly one Tier 2, or two or more Tier 3 only | publish marked Unconfirmed |
 * | a single Tier 3 | hold for the owner |
 *
 * A proposed TURNING_POINT or TECTONIC needs at least two independent sources, at least one of them Tier 1
 * or primary; without that the story publishes with a lower role or magnitude until corroborated.
 * Independence is the clustering's own (`cluster_member.is_independent`, §9.3 step 5).
 */
object Corroborate {

    class Source(val tier: String, val independent: Boolean, val opinion: Boolean)

    private fun strong(tier: String) = tier == "TIER_1" || tier == "PRIMARY"

    fun outcome(sources: List<Source>): Corroboration {
        val counted = sources.filter { it.independent && !it.opinion }
        val tier2 = counted.count { it.tier == "TIER_2" }
        val tier3 = counted.count { it.tier == "TIER_3" }
        return when {
            counted.any { strong(it.tier) } || tier2 >= 2 -> Corroboration.PUBLISH
            tier2 == 1 || tier3 >= 2 -> Corroboration.UNCONFIRMED
            else -> Corroboration.HOLD
        }
    }

    /** Whether the sources can carry a TURNING_POINT or a TECTONIC magnitude (§9.4, PIP-22). */
    fun carriesBigClaims(sources: List<Source>): Boolean {
        val counted = sources.filter { it.independent && !it.opinion }
        return counted.size >= 2 && counted.any { strong(it.tier) }
    }

    /**
     * The role a story publishes with when its sources cannot carry a turning point: the classifier's
     * secondary role when it named one, otherwise ESCALATION, the same direction at a smaller claim.
     */
    fun lowerRole(primary: PlotRole, secondary: PlotRole?): PlotRole =
        if (primary != PlotRole.TURNING_POINT) primary
        else secondary?.takeIf { it != PlotRole.TURNING_POINT } ?: PlotRole.ESCALATION

    /** §10.3: a story that would be TECTONIC without the corroboration publishes as WAVE. */
    fun lowerMagnitude(magnitude: Magnitude): Magnitude = if (magnitude == Magnitude.TECTONIC) Magnitude.WAVE else magnitude
}
