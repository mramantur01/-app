package com.example.util

import com.example.data.db.PhoneContext

/** Speaks short phrases for the driver ("Новый заказ…"). */
expect object VoiceAnnouncer {
    fun speak(context: PhoneContext, text: String)
}
