package com.example.util

import com.example.data.db.PhoneContext
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Speaks short phrases for the driver ("Новый заказ…"). */
actual object VoiceAnnouncer {
    private var tts: TextToSpeech? = null
    private var ready = false

    actual fun speak(context: PhoneContext, text: String) {
        val engine = tts
        if (engine != null && ready) {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "kg_${System.currentTimeMillis()}")
            return
        }
        if (engine != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("ru", "RU")
                ready = true
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "kg_first")
            }
        }
    }
}
