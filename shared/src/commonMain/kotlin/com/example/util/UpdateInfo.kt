package com.example.util

/** A newer version on the website. [byHand]: the person pressed "Проверить", so the window may open even during a trip. */
data class UpdateInfo(val versionCode: Int, val versionName: String, val url: String, val notes: String, val byHand: Boolean = false)
