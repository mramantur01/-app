package com.example.i18n

/** "поездка / поездки / поездок" for a number: 1 поездка, 4 поездки, 7 поездок, 11 поездок, 21 поездка. */
fun tripsWordRu(n: Int): String = when {
    n % 100 in 11..14 -> "поездок"
    n % 10 == 1 -> "поездка"
    n % 10 in 2..4 -> "поездки"
    else -> "поездок"
}
