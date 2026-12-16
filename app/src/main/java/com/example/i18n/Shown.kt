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
