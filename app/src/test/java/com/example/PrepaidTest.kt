package com.example

import com.example.data.model.changedTo
import com.example.data.model.rateAt
import com.example.data.model.DriverBalance
import com.example.data.model.TaxPeriod
import org.junit.Assert.assertEquals
import org.junit.Test
import com.example.ui.accountNeedFor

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

    @Test
    fun newCommissionDoesNotRecountOldOrders() {
        val history = emptyList<com.example.data.model.CommissionPeriod>().changedTo(15, 10, 1_000L)
        assertEquals(10, history.rateAt(999L, 15))
        assertEquals(15, history.rateAt(1_000L, 15))
        assertEquals(history, history.changedTo(15, 15, 2_000L))
        assertEquals(12, emptyList<com.example.data.model.CommissionPeriod>().rateAt(5L, 12))
    }

    @Test
    fun onlyMoneyPaidToTheServiceNeedsNothingOnTheAccount() {
        if (!com.example.util.AppKind.isDriver) return
        val state = com.example.ui.KgTaxiUiState(appConfig = com.example.data.firebase.AppConfig(prepaid = true))
        val order = com.example.data.model.DriverIncomingOrder(
            id = "1", passengerName = "", passengerRating = 5.0, serviceType = com.example.data.model.ServiceType.TAXI,
            tariffName = "", pickupAddress = "", dropoffAddress = "", distanceKm = 1.0, durationMin = 1,
            grossFareSom = 200, upfrontNetEarningsSom = 172, paymentMethodLabel = "Оплата по карте"
        )
        // A transfer to the driver's own card is still charged.
        org.junit.Assert.assertNotNull(state.accountNeedFor(order))
        org.junit.Assert.assertNull(state.accountNeedFor(order.copy(paidToService = true)))
    }
}
