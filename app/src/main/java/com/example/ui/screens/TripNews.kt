package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** What the driver has already looked at on the «Межгород» page, kept on the phone. */
internal class SeenNews(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("intercity_seen", Context.MODE_PRIVATE)

    fun seats(tripId: String): Int = prefs.getInt("seats_$tripId", 0)
    fun chatAt(tripId: String): Long = prefs.getLong("chat_$tripId", 0L)
    fun order(orderId: String): Boolean = prefs.getBoolean("order_$orderId", false)

    fun markTrip(tripId: String, seats: Int, chatAt: Long) = prefs.edit().putInt("seats_$tripId", seats).putLong("chat_$tripId", chatAt).apply()
    fun markOrder(orderId: String) = prefs.edit().putBoolean("order_$orderId", true).apply()
}

internal val NewsCardColor = Color(0xFFFFE0B2)
internal val NewsTextColor = Color(0xFF3E2000)
internal val NewsBorderColor = Color(0xFFE65100)

/** Short coloured marks on a card: something new happened here. */
@Composable
internal fun NewsChips(chips: List<String>) {
    if (chips.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        chips.forEach {
            Surface(shape = RoundedCornerShape(8.dp), color = NewsBorderColor, contentColor = Color.White) {
                Text(it, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
    }
}
