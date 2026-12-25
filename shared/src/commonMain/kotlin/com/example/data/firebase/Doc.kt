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
    /** A database time as milliseconds since 1970. [estimate]: a server time not written yet counts as now. */
    fun getMillis(field: String, estimate: Boolean = false): Long?
    /** Read from the phone's cache, not confirmed by the server. */
    val fromCache: Boolean get() = false
    /** This phone wrote it and the server has not confirmed yet. */
    val hasPendingWrites: Boolean get() = false
    /** Where the document lives, to write to it. Null for documents made up on the phone. */
    val ref: com.example.data.db.DocRef? get() = null
}
