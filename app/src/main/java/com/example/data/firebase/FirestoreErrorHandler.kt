package com.example.data.firebase

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    reportFailure(rootError, operationType, path)
    return jsonString
}

/** "rides/abc123/messages" -> "rides/messages": only the kind of data, never whose it is. */
fun failureArea(path: String?): String =
    path.orEmpty().split('/').filterIndexed { i, part -> i % 2 == 0 && part.isNotBlank() }.joinToString("/").ifBlank { "unknown" }

private val reported = java.util.Collections.synchronizedSet(HashSet<String>())

/**
 * A refused or failed database call goes to the Crashlytics reports, so the owner sees it before users complain.
 * No names, e-mails or ids are sent. Being offline is normal and is not reported; each kind is sent once per app start.
 */
private fun reportFailure(error: Throwable, operation: OperationType, path: String?) {
    if (error is CancellationException) return
    val code = (error as? FirebaseFirestoreException)?.code
    if (code == FirebaseFirestoreException.Code.UNAVAILABLE) return
    val area = failureArea(path)
    val name = "${operation.value} $area: ${code?.name ?: error.javaClass.simpleName}"
    if (!reported.add(name)) return
    runCatching {
        val report = RuntimeException("Database: $name")
        // Reports are grouped by the first line of the trace: one group per operation and kind of data.
        report.stackTrace = arrayOf(StackTraceElement("Database.$area", "${operation.value}_${code?.name ?: "error"}", "Database", 1)) + report.stackTrace
        com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().recordException(report)
    }
}
