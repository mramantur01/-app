package com.example.i18n

import com.example.data.model.KgGeoCatalog
import java.util.Locale

/** Month and weekday names follow the chosen language. */
val dateLocale: Locale get() = if (Lang.en) Locale.US else Locale("ru")

/** Trips are saved with Russian tariff names; this is only what the screen shows. */
fun tariffShown(name: String): String {
    val tariff = KgGeoCatalog.taxiTariffs.firstOrNull { it.nameRu == name }
    return when {
        Lang.en && tariff != null -> tariff.nameEn
        Lang.kg && tariff != null -> tariff.nameKg
        name.startsWith("Доставка") -> t("Доставка", "Жеткирүү") + name.removePrefix("Доставка")
        name == "Межгород" -> t("Межгород", "Шаар аралык")
        else -> name
    }
}

fun paymentShown(code: String): String = when (code.uppercase()) {
    "CASH" -> t("Наличные", "Накталай")
    "CARD" -> t("Банковская карта", "Банк картасы")
    "TRANSFER" -> t("Картой водителю", "Айдоочунун картасына")
    else -> code
}

private val REGIONS = mapOf(
    "Чуйская область" to ("Чүй облусу" to "Chui Region"),
    "Иссык-Кульская область" to ("Ысык-Көл облусу" to "Issyk-Kul Region"),
    "Нарынская область" to ("Нарын облусу" to "Naryn Region"),
    "Таласская область" to ("Талас облусу" to "Talas Region"),
    "Джалал-Абадская область" to ("Жалал-Абад облусу" to "Jalal-Abad Region"),
    "Ошская область" to ("Ош облусу" to "Osh Region"),
    "Баткенская область" to ("Баткен облусу" to "Batken Region"),
    "город Бишкек" to ("Бишкек шаары" to "Bishkek city"),
    "город Ош" to ("Ош шаары" to "Osh city")
)

fun regionShown(name: String): String = when {
    Lang.kg -> REGIONS[name]?.first ?: name
    Lang.en -> REGIONS[name]?.second ?: name
    else -> name
}

private val SETTLEMENT_TYPES = mapOf(
    "Столица" to ("Борбор" to "Capital"),
    "Город" to ("Шаар" to "City"),
    "Посёлок городского типа" to ("Шаар тибиндеги посёлок" to "Urban-type settlement"),
    "Районный центр" to ("Район борбору" to "District centre"),
    "Село" to ("Айыл" to "Village")
)

fun settlementTypeShown(label: String): String = when {
    Lang.kg -> SETTLEMENT_TYPES[label]?.first ?: label
    Lang.en -> SETTLEMENT_TYPES[label]?.second ?: label
    else -> label
}
