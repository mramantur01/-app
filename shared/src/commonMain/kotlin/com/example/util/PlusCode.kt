package com.example.util

private val plusCode = Regex("\\b[23456789CFGHJMPQRVWX]{4,8}\\+[23456789CFGHJMPQRVWX]{0,3}(?![0-9A-Za-z])")

/** "8GQ6+2X, проспект Чуй" -> "проспект Чуй": Google plus codes mean nothing to people. */
fun withoutPlusCode(address: String): String {
    if ('+' !in address) return address
    return address.split(",")
        .map { it.replace(plusCode, "").trim() }
        .filter { it.isNotEmpty() }
        .joinToString(", ")
        .ifEmpty { address }
}
