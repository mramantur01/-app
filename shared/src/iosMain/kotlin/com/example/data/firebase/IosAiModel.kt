@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.data.firebase

import com.example.util.arr
import com.example.util.httpPostJson
import com.example.util.obj
import com.example.util.parseJson
import com.example.util.str
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import swiftPMImport.dev.gitlive.firebase.app.FIRApp

/**
 * Gemini on iPhone, asked directly: Firebase AI for iPhone cannot be called from Kotlin. The same address and
 * the same project as on Android. Without an answer the app falls back to its ready texts.
 */
internal class IosAiModel : AiModel {
    /** The whole answer comes at once. */
    override fun stream(prompt: String): Flow<String> = flow { answer(prompt)?.let { emit(it) } }

    override suspend fun answer(prompt: String): String? {
        val project = FIRApp.defaultApp()?.options ?: return null
        val reply = httpPostJson(
            "https://firebasevertexai.googleapis.com/v1beta/projects/${project.projectID}/models/$AI_MODEL_NAME:generateContent",
            question(prompt).toString(),
            mapOf("x-goog-api-key" to project.APIKey.orEmpty(), "x-ios-bundle-identifier" to project.bundleID),
            timeoutSec = 60
        ) ?: return null
        return parseJson(reply).arr("candidates")?.firstOrNull().obj("content").arr("parts")?.joinToString("") { it.str("text") }
    }

    private fun question(prompt: String): JsonObject = buildJsonObject {
        putJsonArray("contents") { addJsonObject { put("role", "user"); putJsonArray("parts") { addJsonObject { put("text", prompt) } } } }
        putJsonObject("systemInstruction") { putJsonArray("parts") { addJsonObject { put("text", AI_ROLE) } } }
    }
}
