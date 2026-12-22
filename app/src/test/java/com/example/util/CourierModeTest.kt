package com.example.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CourierModeTest {
    @Test fun approvedCourierHasOnlyTheCourierTariff() = assertTrue(CourierMode.isCourierOnly(setOf("courier"), true, "courier"))
    @Test fun driverWithCarIsNotACourier() = assertFalse(CourierMode.isCourierOnly(setOf("economy", "comfort"), true, "driver"))
    @Test fun driverWhoAlsoTakesCourierOrdersKeepsAllTabs() = assertFalse(CourierMode.isCourierOnly(setOf("economy", "courier"), true, "driver"))
    @Test fun waitingCourierBeforeTariffsExist() = assertTrue(CourierMode.isCourierOnly(emptySet(), false, "courier"))
    @Test fun waitingDriverBeforeTariffsExist() = assertFalse(CourierMode.isCourierOnly(emptySet(), false, "driver"))
    @Test fun noRoleChosenMeansDriverTabs() = assertFalse(CourierMode.isCourierOnly(emptySet(), false, null))
}
