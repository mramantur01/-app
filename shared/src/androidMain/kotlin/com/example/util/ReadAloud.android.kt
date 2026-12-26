package com.example.util

import android.speech.tts.TextToSpeech
import com.example.data.db.PhoneContext
import com.example.i18n.AppLanguage
import java.util.Locale

actual class ReadAloud actual constructor(context: PhoneContext, onReady: () -> Unit) {
    private val engine = TextToSpeech(context) { if (it == TextToSpeech.SUCCESS) onReady() }

    actual fun read(text: String, language: AppLanguage) {
        // Phones have no Kyrgyz voice: the Russian one reads it.
        engine.language = if (language == AppLanguage.EN) Locale.US else Locale.Builder().setLanguage("ru").setRegion("RU").build()
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "kg_read")
    }

    actual fun stop() { engine.stop() }
    actual fun close() { engine.stop(); engine.shutdown() }
}
