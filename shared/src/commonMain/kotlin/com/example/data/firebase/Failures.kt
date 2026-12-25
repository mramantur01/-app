package com.example.data.firebase

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

/** "rides/abc123/messages" -> "rides/messages": only the kind of data, never whose it is. */
fun failureArea(path: String?): String =
    path.orEmpty().split('/').filterIndexed { i, part -> i % 2 == 0 && part.isNotBlank() }.joinToString("/").ifBlank { "unknown" }
