package com.example.data.model

import kotlin.math.roundToLong

/**
 * A time span in which the service withholds the state tax from drivers (config/tax, set by the owner).
 * Past spans keep their own rates, so a change never recounts old orders. [to] = 0: still running.
 */
data class TaxPeriod(val from: Long, val to: Long, val incomePercent: Int, val socialPercent: Int) {
    fun covers(millis: Long): Boolean = millis >= from && (to == 0L || millis < to)

    /** Income tax and social fund are rounded separately, the same as in the owner's report. */
    fun taxOn(baseSom: Int): Int =
        (baseSom * incomePercent / 100.0).roundToLong().toInt() + (baseSom * socialPercent / 100.0).roundToLong().toInt()
}

/** The commission that applies to orders made from [from] on. Kept oldest first. */
data class CommissionPeriod(val from: Long, val percent: Int)

/** Percent for an order made at [millis], so a new rate never changes what old orders cost. */
fun List<CommissionPeriod>.rateAt(millis: Long, current: Int): Int =
    if (isEmpty()) current else (lastOrNull { it.from <= millis } ?: first()).percent

/** The history after the owner saves [percent]; [previous] was in force until now. Unchanged when the rate is the same. */
fun List<CommissionPeriod>.changedTo(percent: Int, previous: Int, now: Long): List<CommissionPeriod> {
    if (percent == (lastOrNull()?.percent ?: previous)) return this
    return (ifEmpty { listOf(CommissionPeriod(0L, previous)) } + CommissionPeriod(now, percent)).takeLast(100)
}
