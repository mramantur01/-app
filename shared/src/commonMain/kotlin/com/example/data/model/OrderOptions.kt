package com.example.data.model

/**
 * Extras of the order page. They live in the "Параметры" panel, and the owner can switch each one off
 * for everybody (config/app, field hiddenOptions). The website owner panel uses the same keys.
 */
object OrderOptions {
    const val SCHEDULE = "schedule"
    const val COMMENT = "comment"
    const val SPEED = "speed"
    const val PREFS = "prefs"
    const val ACCESS = "access"
    const val OTHER = "other"
    const val STOP = "stop"
    const val BREAKDOWN = "breakdown"

    val ALL: List<Pair<String, String>> = listOf(
        SCHEDULE to "Заказ на другое время",
        COMMENT to "Комментарий водителю",
        SPEED to "Скорость подачи",
        PREFS to "Пожелания (тихо, багаж, животные)",
        ACCESS to "Помощь водителя",
        OTHER to "Заказ другому человеку",
        STOP to "Остановка по пути",
        BREAKDOWN to "Детализация цены и промокод"
    )
}
