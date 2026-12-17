package com.example

import com.example.data.firebase.recipientPhone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipientPhoneTest {
    @Test
    fun takesTheNumberFromTheNote() {
        assertEquals("+996700112233", recipientPhone("Комментарий: у ворот • Для: Айгуль +996 700 11-22-33 • PIN 1234"))
        assertEquals("0555123456", recipientPhone("Для: Мама 2 0555 123 456"))
        // Only the country code left in the field, or no note at all: the orderer is called.
        assertNull(recipientPhone("Для: Айгуль +996"))
        assertNull(recipientPhone("Комментарий: позвоните +996700112233"))
        assertNull(recipientPhone(null))
    }
}
