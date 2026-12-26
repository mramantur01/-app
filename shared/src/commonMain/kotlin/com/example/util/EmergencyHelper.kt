package com.example.util

import com.example.i18n.t
import com.example.data.db.PhoneContext
import com.example.data.model.GeoPoint

/**
 * Real emergency actions for the SOS button.
 *
 * - Opens the phone dialer with the emergency number pre-filled (no CALL_PHONE permission needed;
 *   the user presses the green button themselves, so a pocket tap never calls by accident).
 * - Opens the SMS app with the user's location for their trusted contacts.
 *
 * 112 is the single emergency number in Kyrgyzstan and works from any mobile phone,
 * also without a SIM card. 102 is the police.
 */
object EmergencyHelper {
    const val EMERGENCY_NUMBER = "112"
    const val POLICE_NUMBER = "102"

    fun mapsLink(point: GeoPoint): String =
        "https://maps.google.com/?q=${point.lat.fixed(6)},${point.lng.fixed(6)}"

    fun buildSosMessage(
        passengerName: String,
        point: GeoPoint,
        address: String,
        carInfo: String?,
        driverName: String?
    ): String = buildString {
        append("SOS! ")
        append(passengerName.ifBlank { t("Пассажир KG Taxi", "KG Taxi жүргүнчүсү") })
        append(t(" нуждается в помощи.\n", " жардамга муктаж.\n"))
        append(t("Где: ", "Кайда: ")).append(address).append('\n')
        append(mapsLink(point)).append('\n')
        if (!carInfo.isNullOrBlank()) append(t("Машина: ", "Унаа: ")).append(carInfo).append('\n')
        if (!driverName.isNullOrBlank()) append(t("Водитель: ", "Айдоочу: ")).append(driverName).append('\n')
        append(t("Экстренная служба: ", "Шашылыш кызмат: ")).append(EMERGENCY_NUMBER)
    }

    /** Opens the dialer with [number] filled in. Returns false if no dialer app exists. */
    fun openDialer(context: PhoneContext, number: String = EMERGENCY_NUMBER): Boolean = context.dial(number)

    /**
     * Opens the SMS app addressed to [phones] with [message] filled in.
     * Returns false if there is nobody to send to or no SMS app.
     */
    fun openSmsToContacts(context: PhoneContext, phones: List<String>, message: String): Boolean {
        val cleaned = phones
            .map { it.filter { ch -> ch.isDigit() || ch == '+' } }
            .filter { it.length >= 6 }
            .distinct()
        if (cleaned.isEmpty()) return false
        return context.writeSms(cleaned, message)
    }
}
