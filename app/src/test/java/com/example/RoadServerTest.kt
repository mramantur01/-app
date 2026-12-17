package com.example

import com.example.util.KyrgyzstanRoutingClient
import com.example.util.RoadServer
import org.junit.Assert.assertEquals
import org.junit.Test

class RoadServerTest {
    @Test
    fun mapboxFirstOnlyWithAKey() {
        assertEquals(2, RoadServer.addresses("1,2;3,4", "a=b", "pk.test").size)
        assertEquals(1, RoadServer.addresses("1,2;3,4", "a=b", "").size)
    }

    @Test
    fun routeWithAStopCountsAllLegs() {
        val body = """{"code":"Ok","routes":[{"legs":[{"distance":1000,"duration":60},{"distance":4000,"duration":540}],
            "geometry":{"coordinates":[[74.5,42.8],[74.6,42.9]]},"distance":5000,"duration":600}]}"""
        val r = KyrgyzstanRoutingClient.parseOsrmResponse(body)!!
        assertEquals(5.0, r.distanceKm, 0.001)
        assertEquals(10, r.durationMin)
    }
}
