package com.example.data.model

/** A stretch of a driver's membership in a taxi park (roles/{uid}.parkSpans). [to] = 0: still in it. */
data class ParkSpan(val park: String, val from: Long, val to: Long)

/** The park's own percent from a moment on (parks/{id}/rates). */
data class ParkRate(val from: Long, val percent: Int)

object TaxiParks {
    /**
     * Where the membership and the park's rates overlap, in the shape of tax periods:
     * the park share is counted exactly like the tax. The website does the same (parkService.ts).
     */
    fun periods(spans: List<ParkSpan>, rates: Map<String, List<ParkRate>>): List<TaxPeriod> = spans.flatMap { span ->
        val list = rates[span.park].orEmpty().sortedBy { it.from }
        list.mapIndexedNotNull { i, rate ->
            val from = maxOf(span.from, rate.from)
            val to = listOfNotNull(span.to, list.getOrNull(i + 1)?.from).filter { it > 0 }.minOrNull() ?: 0L
            if (rate.percent > 0 && (to == 0L || to > from)) TaxPeriod(from, to, rate.percent, 0) else null
        }
    }
}
