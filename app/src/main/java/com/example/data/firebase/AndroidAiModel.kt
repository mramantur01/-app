package com.example.data.firebase

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Gemini through Firebase AI on Android. */
private class AndroidAiModel : AiModel {
    private val model by lazy {
        Firebase.ai.generativeModel(modelName = "gemini-3.8-flash", systemInstruction = content { text(AI_ROLE) })
    }

    override fun stream(prompt: String): Flow<String> = model.generateContentStream(prompt).map { it.text.orEmpty() }
    override suspend fun answer(prompt: String): String? = model.generateContent(prompt).text
}

fun AiRouteAssistant(): AiRouteAssistant = AiRouteAssistant(AndroidAiModel())
