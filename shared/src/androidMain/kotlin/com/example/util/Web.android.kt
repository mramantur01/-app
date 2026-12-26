package com.example.util

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

private val web by lazy { OkHttpClient() }

actual suspend fun httpGet(url: String, headers: Map<String, String>, timeoutSec: Int): String? = withContext(Dispatchers.IO) {
    try {
        val client = web.newBuilder().connectTimeout(timeoutSec.toLong(), TimeUnit.SECONDS).readTimeout(timeoutSec.toLong(), TimeUnit.SECONDS).build()
        val request = Request.Builder().url(url).header("User-Agent", "KGTaxiAndroid/1.0")
        headers.forEach { (name, value) -> request.header(name, value) }
        client.newCall(request.build()).execute().use { if (it.isSuccessful) it.body?.string() else null }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

actual fun logProblem(tag: String, message: String) {
    Log.w(tag, message)
}
