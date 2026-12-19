package com.example.data.model

/** The town of a pickup point: a main city when it is inside or near it, otherwise the nearest settlement. */
fun pickupTown(point: GeoPoint): String? =
    KgGeoCatalog.cities.map { it to KgGeoCatalog.haversineKm(it.center, point) }
        .filter { it.second <= 12.0 }.minByOrNull { it.second }?.first?.name
        ?: KgSettlements.nearest(point)?.name
