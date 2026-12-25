package com.example.data.db

/** Calls to our server functions (SMS code, payouts, top-up QR). */
interface ServerCalls {
    /** Runs the function [name] and returns its answer (maps, lists, strings and numbers). */
    suspend fun call(name: String, data: Map<String, Any?>? = null): Any?
    /** Why the server refused (the same names as the database's), or null when it was not the server (no network). */
    fun errorOf(e: Throwable): DbError?
}
