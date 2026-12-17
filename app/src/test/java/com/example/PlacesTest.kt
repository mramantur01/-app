package com.example

import com.example.data.model.GeoPoint
import com.example.data.model.Places
import org.junit.Assert.assertEquals
import org.junit.Test

class PlacesTest {
    @Test
    fun `places of the city come nearest first`() {
        val all = Places.parse(
            "Кант\tАптека\tДальняя\t\t\t42.90000\t74.85000\n" +
                "Кант\tАптека\tБлизкая\tул. Ленина 1\t\t42.89100\t74.85000\n" +
                "Бишкек\tАптека\tГородская\t\t\t42.89100\t74.85000\n" +
                "испорченная строка\n"
        )
        assertEquals(listOf("Близкая", "Дальняя"), Places.nearest(all, "Кант", GeoPoint(42.89, 74.85)).map { it.name })
    }
}
