package com.example.util

import android.content.Intent
import android.speech.RecognizerIntent

/** The phone's window that turns speech into text. */
fun buildVoiceRecognizerIntent(langCode: String, prompt: String): Intent {
    val locale = when (langCode.uppercase()) {
        "EN" -> "en-US"
        "KG" -> "ky-KG"
        else -> "ru-RU"
    }
    return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
        putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
    }
}
