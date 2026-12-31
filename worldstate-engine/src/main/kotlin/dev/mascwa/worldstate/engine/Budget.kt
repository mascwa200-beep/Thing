package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.BudgetState
import dev.mascwa.worldstate.payload.BudgetSummary

/**
 * The daily spending guard (§14.1, O-11).
 *
 * One rule serves both a paid budget and the owner's "Free" (U-02, alert and stop both US$0): a call
 * is allowed only if what has been spent plus what it is expected to cost stays within the stop. With
 * the stop at zero, a free call (expected cost zero) passes and anything with a cost is refused before
 * it is made. There is no separate "free mode" to forget to switch on.
 */
class Budget(
    val alertUsdPerDay: Double,
    val stopUsdPerDay: Double,
    spentUsdToday: Double = 0.0,
    paidCallsToday: Int = 0,
) {
    init {
        require(alertUsdPerDay >= 0 && stopUsdPerDay >= 0) { "budget limits cannot be negative" }
        require(spentUsdToday >= 0 && paidCallsToday >= 0) { "spending cannot be negative" }
    }

    var spentUsdToday: Double = spentUsdToday
        private set
    var paidCallsToday: Int = paidCallsToday
        private set

    /** Whether a call expected to cost [estimateUsd] may be made now. */
    fun allows(estimateUsd: Double): Boolean {
        require(estimateUsd >= 0) { "a cost estimate cannot be negative" }
        return spentUsdToday + estimateUsd <= stopUsdPerDay
    }

    /** Records what a call actually cost, which is what [state] is decided from. */
    fun record(costUsd: Double) {
        require(costUsd >= 0) { "a recorded cost cannot be negative" }
        if (costUsd > 0) {
            spentUsdToday += costUsd
            paidCallsToday += 1
        }
    }

    /**
     * STOPPED once anything has been spent and the stop is reached; ALERT once anything has been spent
     * and the alert is reached. "Anything has been spent" is what makes a US$0 budget mean "any
     * recorded cost stops spending" rather than "always stopped": with nothing spent there is nothing
     * to alert about, at any limit.
     */
    val state: BudgetState
        get() = when {
            spentUsdToday > 0 && spentUsdToday >= stopUsdPerDay -> BudgetState.STOPPED
            spentUsdToday > 0 && spentUsdToday >= alertUsdPerDay -> BudgetState.ALERT
            else -> BudgetState.OK
        }

    fun summary(): BudgetSummary = BudgetSummary(alertUsdPerDay, stopUsdPerDay, spentUsdToday, paidCallsToday, state)

    companion object {
        fun from(config: EffectiveConfig): Budget =
            Budget(config.double("budget", "alert_usd_per_day"), config.double("budget", "stop_usd_per_day"))
    }
}
