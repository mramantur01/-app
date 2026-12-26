package com.example.util

import com.example.data.local.LocalProfileEntity
import com.example.data.local.LocalTripEntity

/** What is drawn on the page of the report, in points from the top left corner. [y] of a text is the line it stands on. */
sealed interface PageMark {
    data class Words(val text: String, val x: Float, val y: Float, val style: PageStyle) : PageMark
    data class Line(val y: Float, val fromX: Float, val toX: Float) : PageMark
    /** The black band on top. */
    data class Band(val height: Float) : PageMark
}

enum class PageInk { BLACK, DARK_GRAY, LIGHT_GRAY, WHITE }

enum class PageStyle(val size: Float, val ink: PageInk, val bold: Boolean = false, val mono: Boolean = false) {
    TITLE(22f, PageInk.WHITE, bold = true),
    UNDER_TITLE(11f, PageInk.LIGHT_GRAY),
    HEADING(14f, PageInk.BLACK, bold = true),
    BODY(11f, PageInk.DARK_GRAY),
    SUM(12f, PageInk.BLACK, bold = true, mono = true)
}

/** The report about the trips, or the receipt of one: one A4 page. Each phone draws it into its own PDF. */
object TripsReport {
    const val WIDTH = 595
    const val HEIGHT = 842

    fun page(profile: LocalProfileEntity, trips: List<LocalTripEntity>, singleTrip: LocalTripEntity? = null, now: Long = nowMillis()): List<PageMark> = buildList {
        fun words(text: String, x: Float, y: Float, style: PageStyle) { add(PageMark.Words(text, x, y, style)) }
        fun line(y: Float) { add(PageMark.Line(y, 36f, 559f)) }
        fun time(millis: Long) = formatDate(millis, "dd.MM.yyyy HH:mm")

        add(PageMark.Band(105f))
        words("KG TAXI", 36f, 48f, PageStyle.TITLE)
        words(if (singleTrip != null) "ОФИЦИАЛЬНЫЙ ЭЛЕКТРОННЫЙ ЧЕК" else "ОТЧЁТ ПО ПОЕЗДКАМ И РАСХОДАМ", 36f, 70f, PageStyle.UNDER_TITLE)
        words("Сформировано: ${time(now)}", 36f, 88f, PageStyle.UNDER_TITLE)

        var y = 135f
        words("Пассажир: ${profile.displayName}", 36f, y, PageStyle.HEADING)
        y += 18f
        words("Телефон: ${profile.phone}   |   Город: ${profile.preferredCity}", 36f, y, PageStyle.BODY)
        if (profile.businessProfileActive) {
            y += 16f
            words("Корпоративный профиль B2B: ${profile.companyName} (${profile.companyEmail})", 36f, y, PageStyle.BODY)
        }
        y += 16f
        line(y)
        y += 24f

        val list = if (singleTrip != null) listOf(singleTrip) else trips.take(15)
        val totalSum = list.sumOf { it.totalPriceSom + it.tipSom }
        val totalKm = list.sumOf { it.distanceKm }
        words("Сводка: поездок — ${list.size}, дистанция — ${totalKm.fixed(1)} км, итого — $totalSum сом", 36f, y, PageStyle.SUM)
        y += 28f

        list.forEachIndexed { index, trip ->
            if (y > 760f) return@forEachIndexed
            words("${index + 1}. [${trip.serviceType}] ${trip.tariffName} • ${trip.city} • ${time(trip.createdAtMillis)}", 36f, y, PageStyle.HEADING)
            y += 16f
            words("Откуда: ${trip.pickupAddress.take(72)}", 44f, y, PageStyle.BODY)
            y += 14f
            words("Куда: ${trip.dropoffAddress.take(72)}", 44f, y, PageStyle.BODY)
            y += 14f
            val driver = if (trip.driverName.isNotBlank()) "Водитель: ${trip.driverName} (${trip.driverCar})" else "Сервис KG Taxi"
            words("$driver  |  PIN: ${trip.safetyPin}", 44f, y, PageStyle.BODY)
            y += 15f
            words("Оплата: ${trip.paymentMethod}  |  Дистанция: ${trip.distanceKm.fixed(1)} км  |  Сумма: ${trip.totalPriceSom} сом (+чаевые ${trip.tipSom} сом)", 44f, y, PageStyle.SUM)
            y += 12f
            line(y)
            y += 20f
        }

        words("KG Taxi Kyrgyzstan • Поддержка 24/7 • Безопасность SOS 112", 36f, 818f, PageStyle.BODY)
    }
}
