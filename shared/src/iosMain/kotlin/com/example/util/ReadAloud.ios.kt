package com.example.util

import com.example.data.db.PhoneContext
import com.example.i18n.AppLanguage
import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechUtterance

actual class ReadAloud actual constructor(context: PhoneContext, onReady: () -> Unit) {
    private val voice = AVSpeechSynthesizer()

    init { onReady() }

    actual fun read(text: String, language: AppLanguage) {
        stop()
        val words = AVSpeechUtterance.speechUtteranceWithString(text)
        // Phones have no Kyrgyz voice: the Russian one reads it.
        words.voice = AVSpeechSynthesisVoice.voiceWithLanguage(if (language == AppLanguage.EN) "en-US" else "ru-RU")
        voice.speakUtterance(words)
    }

    actual fun stop() { voice.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate) }
    actual fun close() = stop()
}
