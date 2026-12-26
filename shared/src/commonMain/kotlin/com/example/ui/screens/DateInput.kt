package com.example.ui.screens

/** Typing helper: keeps digits and puts dots, "01011990" -> "01.01.1990". */
fun formatRuDateInput(raw: String): String {
    val d = raw.filter { it.isDigit() }.take(8)
    return buildString {
        d.forEachIndexed { i, ch ->
            if (i == 2 || i == 4) append('.')
            append(ch)
        }
    }
}
