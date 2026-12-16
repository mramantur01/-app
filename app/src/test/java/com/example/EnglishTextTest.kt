package com.example

import com.example.i18n.Lang
import com.example.i18n.t
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class EnglishTextTest {
    @After fun reset() { Lang.en = false }

    @Test fun plainAndFilledTextsAreTranslated() {
        Lang.en = true
        assertEquals("Profile", t("Профиль", "Профиль"))
        assertEquals("Call", t("Позвонить", "Чалуу"))
        val minutes = 7
        assertEquals("Pickup 7 min", t("Подача $minutes мин", ""))
        assertEquals("350 som", t("${350} сом", ""))
        assertEquals("Unknown text", t("Unknown text", ""))
    }

    @Test fun russianStaysWithoutEnglish() {
        assertEquals("Профиль", t("Профиль", "Профиль"))
    }
}
