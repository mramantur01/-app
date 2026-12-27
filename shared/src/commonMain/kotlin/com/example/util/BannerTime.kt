package com.example.util

/** How long a message stays on the screen: a long one has to be read to the end. */
fun bannerMillis(text: String): Long = (text.length * 65L).coerceIn(3_000L, 9_000L)
