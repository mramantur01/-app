package com.example.util

import kotlin.math.roundToInt

data class SplitCalculationResult(
    val grossSom: Int,
    val commissionPercent: Int,
    val ownerCommissionSom: Int,
    val driverNetSom: Int
)

/** How an order's price is split between the service (commission) and the driver. */
object OrderSplit {

    fun calculate(
        grossSom: Int,
        commissionPercent: Int,
        commissionFreeShiftActive: Boolean = false
    ): SplitCalculationResult {
        val safeGross = grossSom.coerceAtLeast(0)
        if (commissionFreeShiftActive) {
            return SplitCalculationResult(
                grossSom = safeGross,
                commissionPercent = 0,
                ownerCommissionSom = 0,
                driverNetSom = safeGross
            )
        }
        val pct = commissionPercent.coerceIn(1, 35)
        val ownerCut = (safeGross * (pct / 100.0)).roundToInt().coerceIn(0, safeGross)
        val driverCut = (safeGross - ownerCut).coerceAtLeast(0)
        return SplitCalculationResult(
            grossSom = safeGross,
            commissionPercent = pct,
            ownerCommissionSom = ownerCut,
            driverNetSom = driverCut
        )
    }
}
