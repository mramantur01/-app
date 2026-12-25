package com.example.ui.components

/** Turns what people type into +996XXXXXXXXX. Returns null if it can't be a Kyrgyz mobile number. */
fun normalizeKgPhone(raw: String): String? {
    val digits = raw.filter { it.isDigit() }
    val national = when {
        digits.startsWith("996") && digits.length == 12 -> digits.drop(3)
        digits.startsWith("0") && digits.length == 10 -> digits.drop(1)
        digits.length == 9 -> digits
        else -> return null
    }
    // Kyrgyz mobile numbers are 9 digits and start with 2, 5, 7 or 9.
    if (national.first() !in "2579") return null
    return "+996$national"
}
