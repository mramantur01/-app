package com.example.util

import com.example.data.db.PhoneContext
import com.example.i18n.AppLanguage

/** The phone's own voice. */
expect class ReadAloud(context: PhoneContext, onReady: () -> Unit) {
    /** Reads [text] instead of what was being read. */
    fun read(text: String, language: AppLanguage)
    fun stop()
    /** Call when the screen goes away. */
    fun close()
}
