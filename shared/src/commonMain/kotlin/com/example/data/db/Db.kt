package com.example.data.db

import com.example.data.firebase.Doc
import kotlinx.coroutines.flow.Flow

/**
 * The KG Taxi database (Firestore), called the same way on Android and iPhone.
 * Android wraps the Firebase Android SDK, iPhone the Firebase iOS SDK; the shared code sees only this.
 */
interface Db {
    fun collection(path: String): CollRef
    fun document(path: String): DocRef
    fun batch(): Batch
    /** Reads and writes as one step; [block] may run again when someone changed the same documents meanwhile. */
    suspend fun <T> runTransaction(block: (Tx) -> T): T
    /** The database's reason for [e], or null when [e] did not come from the database. */
    fun errorOf(e: Throwable): DbError?
    /** Logs a failed call and sends it to the crash reports (no names or ids). */
    fun report(e: Throwable, operation: com.example.data.firebase.OperationType, path: String?)
}

interface Query {
    fun whereEqualTo(field: String, value: Any?): Query
    fun whereIn(field: String, values: List<Any>): Query
    fun whereArrayContains(field: String, value: Any): Query
    fun whereGreaterThan(field: String, value: Any): Query
    fun whereGreaterThanOrEqualTo(field: String, value: Any): Query
    fun whereLessThan(field: String, value: Any): Query
    fun whereLessThanOrEqualTo(field: String, value: Any): Query
    fun orderBy(field: String, descending: Boolean = false): Query
    fun limit(n: Long): Query
    fun limitToLast(n: Long): Query
    /** [fromServer]: skip the phone's cache. */
    suspend fun get(fromServer: Boolean = false): QuerySnap
    fun snapshots(): Flow<QuerySnap>
}

/** The documents a query found; [fromCache] and [hasPendingWrites] say how fresh they are. */
class QuerySnap(val documents: List<Doc>, val fromCache: Boolean = false, val hasPendingWrites: Boolean = false)

interface CollRef : Query {
    val id: String
    val path: String
    fun document(id: String): DocRef
    /** A new document with a random id (not written yet). */
    fun document(): DocRef
    suspend fun add(data: Map<String, Any?>): DocRef
}

interface DocRef {
    val id: String
    val path: String
    fun collection(name: String): CollRef
    suspend fun get(fromServer: Boolean = false): Doc
    /** [withMetadata]: also when only the cache / pending-write state changes. */
    fun snapshots(withMetadata: Boolean = false): Flow<Doc>
    suspend fun set(data: Map<String, Any?>, merge: Boolean = false)
    suspend fun update(data: Map<String, Any?>)
    suspend fun update(field: String, value: Any?) = update(mapOf(field to value))
    suspend fun delete()

    /** Writes without waiting: the database keeps it until there is network. [onDone] runs after the server took it. */
    fun send(data: Map<String, Any?>, merge: Boolean = false, onDone: (() -> Unit)? = null)
    /** Updates without waiting (see [send]); refused quietly when the document does not exist or the rules say no. */
    fun sendUpdate(data: Map<String, Any?>, onDone: (() -> Unit)? = null)
    fun sendUpdate(field: String, value: Any?) = sendUpdate(mapOf(field to value))
    /** Deletes without waiting. */
    fun sendDelete()
}

interface Batch {
    fun set(ref: DocRef, data: Map<String, Any?>, merge: Boolean = false): Batch
    fun update(ref: DocRef, data: Map<String, Any?>): Batch
    fun delete(ref: DocRef): Batch
    suspend fun commit()
}

interface Tx {
    fun get(ref: DocRef): Doc
    fun set(ref: DocRef, data: Map<String, Any?>, merge: Boolean = false): Tx
    fun update(ref: DocRef, data: Map<String, Any?>): Tx
    fun delete(ref: DocRef): Tx
}

/** Values the database fills in itself. */
sealed interface DbValue
/** The server's clock at the moment of writing. */
data object ServerTime : DbValue
data class Increment(val by: Long) : DbValue
data class ArrayUnion(val items: List<Any?>) : DbValue
data class ArrayRemove(val items: List<Any?>) : DbValue
/** Removes the field. */
data object DeleteField : DbValue

/**
 * A moment stored as a database timestamp, read back from nested maps and lists too.
 * Kept to the nanosecond, so a time copied to another document equals the original (the rules compare them).
 */
data class DbTime(val seconds: Long, val nanos: Int = 0) {
    val millis: Long get() = seconds * 1000 + nanos / 1_000_000

    companion object {
        fun ofMillis(ms: Long) = DbTime(ms.floorDiv(1000L), (ms.mod(1000L) * 1_000_000).toInt())
    }
}

/** Why the database refused, the same names as Firestore's error codes. */
enum class DbError {
    OK, CANCELLED, UNKNOWN, INVALID_ARGUMENT, DEADLINE_EXCEEDED, NOT_FOUND, ALREADY_EXISTS, PERMISSION_DENIED,
    RESOURCE_EXHAUSTED, FAILED_PRECONDITION, ABORTED, OUT_OF_RANGE, UNIMPLEMENTED, INTERNAL, UNAVAILABLE,
    DATA_LOSS, UNAUTHENTICATED
}
