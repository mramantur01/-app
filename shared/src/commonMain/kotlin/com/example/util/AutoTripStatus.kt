package com.example.util

/**
 * "На месте" and "В пути" switching by themselves, from the car's GPS. Arriving: the car is at the
 * pickup point. Leaving with the passenger: after being there, two readings in a row far from it.
 */
class AutoTripStatus {
    enum class Step { NONE, ARRIVE, START }

    private var wasAtPickup = false
    private var awayReadings = 0

    fun reset() {
        wasAtPickup = false
        awayReadings = 0
    }

    fun onFix(kmFromPickup: Double, waiting: Boolean, autoArrive: Boolean, autoStart: Boolean): Step {
        if (!waiting) {
            reset()
            return if (autoArrive && kmFromPickup <= ARRIVE_KM) Step.ARRIVE else Step.NONE
        }
        if (kmFromPickup <= NEAR_KM) {
            wasAtPickup = true
            awayReadings = 0
            return Step.NONE
        }
        awayReadings = if (wasAtPickup && kmFromPickup >= LEFT_KM) awayReadings + 1 else 0
        return if (autoStart && awayReadings >= 2) Step.START else Step.NONE
    }

    companion object {
        const val ARRIVE_KM = 0.08
        const val NEAR_KM = 0.12
        const val LEFT_KM = 0.25
    }
}
