package com.example

import com.example.util.LocationAndVoiceHelper.withoutPlusCode
import org.junit.Assert.assertEquals
import org.junit.Test

class PlusCodeTest {
    @Test
    fun mapCodesAreRemovedFromAddresses() {
        assertEquals("Буслаева, Кант", withoutPlusCode("Буслаева, VRMX+V6G, Кант"))
        assertEquals("Кант", withoutPlusCode("VRMX+V6 Кант"))
        assertEquals("Абдраимова, 78, Кант", withoutPlusCode("Абдраимова, 78, Кант"))
        assertEquals("Дом 5+7, Кант", withoutPlusCode("Дом 5+7, Кант"))
    }
}
