package com.example.i18n

import java.util.Locale

/** Month and weekday names follow the chosen language. */
val dateLocale: Locale get() = if (Lang.en) Locale.US else Locale("ru")
