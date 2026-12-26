package com.example.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

// Answers of map and weather services, read without failing: what is missing is just empty.

internal fun parseJson(text: String): JsonElement? = runCatching { Json.parseToJsonElement(text) }.getOrNull()

internal fun JsonElement?.obj(key: String): JsonObject? = (this as? JsonObject)?.get(key) as? JsonObject
internal fun JsonElement?.arr(key: String): JsonArray? = (this as? JsonObject)?.get(key) as? JsonArray
internal fun JsonElement?.str(key: String): String = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()

/** Not a number (NaN) when it is missing. */
internal fun JsonElement?.num(key: String): Double = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.doubleOrNull ?: Double.NaN
internal fun JsonArray.num(index: Int): Double = (getOrNull(index) as? JsonPrimitive)?.doubleOrNull ?: Double.NaN
