package com.example

import com.example.data.model.DriverBalance
import com.example.data.model.TaxPeriod
import org.junit.Assert.assertEquals
import org.junit.Test

class PrepaidTest {
    @Test
    fun accountIsWhatIsLeftAfterTheCharges() {
        assertEquals(250, DriverBalance(commissionSom = 50, paidSom = 300).accountSom)
        assertEquals(-20, DriverBalance(commissionSom = 20).accountSom)
    }

    @Test
    fun orderFeeIsCommissionPlusActiveTaxAndPark() {
        val tax = TaxPeriod(0L, 0L, 1, 1)
        val ended = TaxPeriod(0L, 500L, 10, 0)
        assertEquals(20, DriverBalance.orderFee(200, 10, emptyList(), 1_000L))
        assertEquals(24, DriverBalance.orderFee(200, 10, listOf(tax, ended), 1_000L))
    }
}
