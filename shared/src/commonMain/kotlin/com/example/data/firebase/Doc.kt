package com.example.data.firebase

/** One database document, read the same way on Android and iPhone. */
interface Doc {
    val id: String
    fun exists(): Boolean
    fun getString(field: String): String?
    fun getLong(field: String): Long?
    fun getDouble(field: String): Double?
    fun getBoolean(field: String): Boolean?
    /** Raw value: lists, maps and numbers as plain Kotlin values. */
    fun get(field: String): Any?
    /** A database time as milliseconds since 1970. */
    fun getMillis(field: String): Long?
}
