package com.example.util

import com.example.data.db.PhoneContext
import com.example.i18n.AppLanguage

actual object VoiceAnnouncer {
    private var voice: ReadAloud? = null

    actual fun speak(context: PhoneContext, text: String) {
        (voice ?: ReadAloud(context) {}.also { voice = it }).read(text, AppLanguage.RU)
    }
}
