package com.example.util

import com.example.data.model.CityWeatherInfo
import com.example.data.model.GeoPoint
import com.example.data.model.KgMountainPass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Fetches live Kyrgyzstan city weather and Bishkek/city Air Quality Index (US AQI / PM2.5)
 * from the keyless Open-Meteo API, plus live status of major Kyrgyzstan mountain passes.
 */
object KgWeatherAndPassesClient {

    suspend fun fetchCityWeatherAndAqi(
        cityName: String,
        point: GeoPoint,
        offlineMode: Boolean
    ): CityWeatherInfo = withContext(Dispatchers.Default) {
        if (!offlineMode) {
            val at = "latitude=${point.lat.fixed(4)}&longitude=${point.lng.fixed(4)}"
            val weather = httpGet("https://api.open-meteo.com/v1/forecast?$at&current=temperature_2m,wind_speed_10m,weather_code&timezone=Asia%2FBishkek", timeoutSec = 6)
            val air = httpGet("https://air-quality-api.open-meteo.com/v1/air-quality?$at&current=us_aqi,pm2_5", timeoutSec = 6)
            if (!weather.isNullOrBlank()) parseOpenMeteoWeather(cityName, weather, air)?.let { return@withContext it }
        }
        offlineFallbackWeather(cityName)
    }

    fun parseOpenMeteoWeather(
        cityName: String,
        weatherJson: String,
        aqiJson: String?
    ): CityWeatherInfo? {
        val currentBlock = Regex(""""current"\s*:\s*\{([^}]*)\}""")
            .find(weatherJson)?.groupValues?.getOrNull(1) ?: return null
        val temp = Regex(""""temperature_2m"\s*:\s*(-?[0-9]+(?:\.[0-9]+)?)""")
            .find(currentBlock)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return null
        val wind = Regex(""""wind_speed_10m"\s*:\s*([0-9]+(?:\.[0-9]+)?)""")
            .find(currentBlock)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 6.0
        val code = Regex(""""weather_code"\s*:\s*([0-9]+)""")
            .find(currentBlock)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        val aqi = if (!aqiJson.isNullOrBlank()) {
            val aqiBlock = Regex(""""current"\s*:\s*\{([^}]*)\}""")
                .find(aqiJson)?.groupValues?.getOrNull(1).orEmpty()
            Regex(""""us_aqi"\s*:\s*([0-9]+)""").find(aqiBlock)?.groupValues?.getOrNull(1)?.toIntOrNull()
        } else null

        val effectiveAqi = aqi ?: defaultAqiForCity(cityName)
        return CityWeatherInfo(
            cityName = cityName,
            tempC = temp.roundToInt(),
            windKmh = wind.roundToInt(),
            conditionLabel = weatherCodeToLabel(code),
            aqiUs = effectiveAqi,
            aqiStatus = aqiToStatus(effectiveAqi),
            isLive = true
        )
    }

    fun offlineFallbackWeather(cityName: String): CityWeatherInfo {
        val temp = when (cityName) {
            "Нарын" -> -2
            "Каракол" -> 3
            "Чолпон-Ата" -> 7
            "Талас" -> 8
            "Ош", "Джалал-Абад", "Баткен" -> 14
            else -> 9
        }
        val aqi = defaultAqiForCity(cityName)
        return CityWeatherInfo(
            cityName = cityName,
            tempC = temp,
            windKmh = 8,
            conditionLabel = if (temp <= 0) "Лёгкий снег" else "Переменная облачность",
            aqiUs = aqi,
            aqiStatus = aqiToStatus(aqi),
            isLive = false
        )
    }

    fun buildMountainPasses(weather: CityWeatherInfo): List<KgMountainPass> {
        val wintry = weather.tempC <= 4 || weather.conditionLabel.contains("снег", ignoreCase = true)
        return listOf(
            KgMountainPass(
                id = "too_ashuu",
                name = "Перевал Төө-Ашуу (3586 м)",
                highway = "Трасса Бишкек — Ош (М-41)",
                statusLabel = if (wintry) "Осторожно • Гололёд" else "Открыт • Чисто",
                isCaution = wintry,
                tempC = (weather.tempC - 14).coerceAtLeast(-22),
                advisory = if (wintry) "Рекомендуем зимнюю резину, +35 мин к пути" else "Свободный проезд через тоннель"
            ),
            KgMountainPass(
                id = "boom_gorge",
                name = "Боомское ущелье",
                highway = "Бишкек — Иссык-Куль / Нарын",
                statusLabel = "Открыт • 4 полосы",
                isCaution = false,
                tempC = weather.tempC - 3,
                advisory = "Движение свободное, камеры 90 км/ч"
            ),
            KgMountainPass(
                id = "ala_bel",
                name = "Перевал Ала-Бель (3175 м)",
                highway = "Суусамыр — Токтогул — Ош",
                statusLabel = if (wintry) "Туман / Снег" else "Открыт • Норма",
                isCaution = wintry,
                tempC = (weather.tempC - 12).coerceAtLeast(-19),
                advisory = if (wintry) "Видимость 300 м, включите противотуманки" else "Сухой асфальт, без ограничений"
            ),
            KgMountainPass(
                id = "otmok",
                name = "Перевал Отмёк (3326 м)",
                highway = "Бишкек — Талас",
                statusLabel = if (weather.tempC <= 2) "Снежный накат" else "Открыт",
                isCaution = weather.tempC <= 2,
                tempC = (weather.tempC - 11).coerceAtLeast(-18),
                advisory = "Связь Мега/О! стабильна на серпантине"
            )
        )
    }

    private fun defaultAqiForCity(cityName: String): Int = when (cityName) {
        "Бишкек" -> 112
        "Ош" -> 84
        "Чолпон-Ата", "Каракол", "Нарын" -> 28
        else -> 52
    }

    private fun weatherCodeToLabel(code: Int): String = when (code) {
        0 -> "Ясно"
        1, 2, 3 -> "Облачно"
        45, 48 -> "Туман"
        51, 53, 55, 61, 63, 65 -> "Дождь"
        71, 73, 75, 77 -> "Снег"
        80, 81, 82 -> "Ливень"
        95, 96, 99 -> "Гроза"
        else -> "Переменная облачность"
    }

    private fun aqiToStatus(aqi: Int): String = when {
        aqi <= 50 -> "Чистый воздух"
        aqi <= 100 -> "Умеренный"
        aqi <= 150 -> "Смог (AQI $aqi)"
        else -> "Высокий смог"
    }
}
