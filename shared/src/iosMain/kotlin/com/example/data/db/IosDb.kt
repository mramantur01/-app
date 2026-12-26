@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.example.data.db

import com.example.data.firebase.Doc
import com.example.data.firebase.OperationType
import com.example.data.firebase.failureArea
import com.example.util.concurrentMap
import com.example.util.logProblem
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSError
import platform.Foundation.NSNull
import swiftPMImport.dev.gitlive.firebase.app.FIRTimestamp
import swiftPMImport.dev.gitlive.firebase.crashlytics.FIRCrashlytics
import swiftPMImport.dev.gitlive.firebase.crashlytics.FIRExceptionModel
import swiftPMImport.dev.gitlive.firebase.crashlytics.FIRStackFrame
import swiftPMImport.dev.gitlive.firebase.firestore.FIRCollectionReference
import swiftPMImport.dev.gitlive.firebase.firestore.FIRDocumentReference
import swiftPMImport.dev.gitlive.firebase.firestore.FIRDocumentSnapshot
import swiftPMImport.dev.gitlive.firebase.firestore.FIRFieldValue
import swiftPMImport.dev.gitlive.firebase.firestore.FIRFirestore
import swiftPMImport.dev.gitlive.firebase.firestore.FIRFirestoreErrorDomain
import swiftPMImport.dev.gitlive.firebase.firestore.FIRFirestoreSource
import swiftPMImport.dev.gitlive.firebase.firestore.FIRListenerRegistrationProtocol
import swiftPMImport.dev.gitlive.firebase.firestore.FIRQuery
import swiftPMImport.dev.gitlive.firebase.firestore.FIRQuerySnapshot
import swiftPMImport.dev.gitlive.firebase.firestore.FIRServerTimestampBehavior
import swiftPMImport.dev.gitlive.firebase.firestore.FIRTransaction
import swiftPMImport.dev.gitlive.firebase.firestore.FIRWriteBatch
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The shared [Db] over the Firebase iOS SDK. It answers the way the Android one does, mistakes included. */
class IosDb(private val firestore: FIRFirestore) : Db {
    override fun collection(path: String): CollRef = IColl(firestore.collectionWithPath(checkCollectionPath(path)))
    override fun document(path: String): DocRef = IDocRef(firestore.documentWithPath(checkDocumentPath(path)))
    override fun batch(): Batch = IBatch(firestore.batch())

    /** [block] may run several times, so only what the last run did counts: its result, or the reason it gave up. */
    override suspend fun <T> runTransaction(block: (Tx) -> T): T = suspendCancellableCoroutine { waiting ->
        var last: Result<T>? = null
        firestore.runTransactionWithBlock({ transaction, problem ->
            val run = runCatching { block(ITx(transaction!!)) }
            last = run
            run.exceptionOrNull()?.let { problem?.pointed?.value = it.asNSError() }
            null
        }) { _, error ->
            val gaveUp = last?.exceptionOrNull()
            when {
                error == null -> waiting.resumeWith(last!!)
                gaveUp != null -> waiting.resumeWithException(gaveUp)
                else -> waiting.resumeWithException(error.asDbException())
            }
        }
    }

    override fun errorOf(e: Throwable): DbError? = (e as? IosDbException)?.code

    override fun report(e: Throwable, operation: OperationType, path: String?) {
        val causes = generateSequence(e) { it.cause }
        val root = causes.firstOrNull { it is IosDbException } ?: causes.firstOrNull { it !is CancellationException } ?: return
        val area = failureArea(path)
        val reason = (root as? IosDbException)?.code?.name ?: root::class.simpleName ?: "error"
        logProblem("Database", "${operation.value} $area: $reason")
        // Being offline is normal; each kind of failure is sent once per app start.
        if (reason == DbError.UNAVAILABLE.name || reported.put("${operation.value} $area $reason", true) != null) return
        FIRCrashlytics.crashlytics().recordExceptionModel(
            FIRExceptionModel(name = "Database.$area", reason = "${operation.value}: $reason").apply {
                // Reports are grouped by the first line of the trace: one group per operation and kind of data.
                setStackTrace(listOf(FIRStackFrame.stackFrameWithSymbol("${operation.value}_$reason", file = "Database.$area", line = 1)))
            }
        )
    }

    private val reported = concurrentMap<String, Boolean>()
}

/** A refusal of the database. The text starts with the code's name, as on Android: some screens look for it. */
class IosDbException(val code: DbError, text: String, val native: NSError) : Exception("${code.name}: $text")

private fun NSError.asDbException() = IosDbException(
    (if (domain == FIRFirestoreErrorDomain) DbError.entries.getOrNull(code.toInt()) else null) ?: DbError.UNKNOWN,
    localizedDescription, this
)

/**
 * What a transaction tells the database when it stops. The database's own error goes back as the same object, and the
 * database may try again; our own refusal ("the seat is taken") is a stranger to it and ends the transaction at once.
 */
private fun Throwable.asNSError(): NSError =
    (this as? IosDbException)?.native ?: NSError.errorWithDomain("com.kgtaxi.app", code = 1, userInfo = null)

/** Shared values -> what the iOS SDK writes. The data is already checked (see DbChecks.kt). */
private fun toIos(v: Any?): Any? = when (v) {
    is ServerTime -> FIRFieldValue.fieldValueForServerTimestamp()
    is Increment -> FIRFieldValue.fieldValueForIntegerIncrement(v.by)
    is ArrayUnion -> FIRFieldValue.fieldValueForArrayUnion(v.items.map { toIos(it) ?: NSNull.`null`() })
    is ArrayRemove -> FIRFieldValue.fieldValueForArrayRemove(v.items.map { toIos(it) ?: NSNull.`null`() })
    is DeleteField -> FIRFieldValue.fieldValueForDelete()
    is DbTime -> FIRTimestamp(seconds = v.seconds, nanoseconds = v.nanos)
    is Enum<*> -> v.name
    is Map<*, *> -> v.entries.associate { (k, x) -> k to toIos(x) }
    is List<*> -> v.map(::toIos)
    else -> v
}

private fun iosMap(data: Map<String, Any?>): Map<Any?, *> = data.entries.associate { (k, x) -> k to toIos(x) }

private fun newData(data: Map<String, Any?>, merge: Boolean): Map<Any?, *> { checkNewData(data, merge); return iosMap(data) }
private fun changes(data: Map<String, Any?>): Map<Any?, *> { checkChanges(data); return iosMap(data) }

/** What the iOS SDK reads -> shared values (times inside maps and lists become [DbTime]). */
private fun fromIos(v: Any?): Any? = when (v) {
    is NSNull -> null
    is FIRTimestamp -> DbTime(v.seconds, v.nanoseconds)
    is Map<*, *> -> v.entries.associate { (k, x) -> k to fromIos(x) }
    is List<*> -> v.map(::fromIos)
    else -> v
}

private suspend fun <T : Any> answer(start: ((T?, NSError?) -> Unit) -> Unit): T = suspendCancellableCoroutine { waiting ->
    start { result, error ->
        if (result != null && error == null) waiting.resume(result)
        else waiting.resumeWithException(error?.asDbException() ?: IllegalStateException("The database gave no answer"))
    }
}

private suspend fun finished(start: ((NSError?) -> Unit) -> Unit): Unit = suspendCancellableCoroutine { waiting ->
    start { error -> if (error == null) waiting.resume(Unit) else waiting.resumeWithException(error.asDbException()) }
}

/** Watches until the collector leaves. A refusal ends the flow as a cancellation with the reason inside, as on Android. */
private fun <T : Any> watch(start: ((T?, NSError?) -> Unit) -> FIRListenerRegistrationProtocol): Flow<T> = callbackFlow {
    val listener = start { news, error ->
        if (error != null) cancel("Error getting snapshot", error.asDbException()) else if (news != null) trySend(news)
    }
    awaitClose { listener.remove() }
}.buffer(Channel.UNLIMITED)

private fun source(fromServer: Boolean) =
    if (fromServer) FIRFirestoreSource.FIRFirestoreSourceServer else FIRFirestoreSource.FIRFirestoreSourceDefault

/** An iPhone Firestore document seen through the shared [Doc]. */
private class IDoc(private val s: FIRDocumentSnapshot) : Doc {
    private fun raw(field: String): Any? = s.valueForField(checkField(field))
    override val id: String get() = s.documentID
    override fun exists(): Boolean = s.exists
    override fun getString(field: String): String? = raw(field) as? String
    override fun getLong(field: String): Long? = (raw(field) as? Number)?.toLong()
    override fun getDouble(field: String): Double? = (raw(field) as? Number)?.toDouble()
    override fun getBoolean(field: String): Boolean? = raw(field) as? Boolean
    override fun get(field: String): Any? = fromIos(raw(field))
    override fun getMillis(field: String, estimate: Boolean): Long? = (fromIos(
        if (estimate) s.valueForField(checkField(field), FIRServerTimestampBehavior.FIRServerTimestampBehaviorEstimate) else raw(field)
    ) as? DbTime)?.millis
    override val fromCache: Boolean get() = s.metadata.fromCache
    override val hasPendingWrites: Boolean get() = s.metadata.pendingWrites
    override val ref: DocRef get() = IDocRef(s.reference)
}

private fun FIRQuerySnapshot.shared() =
    QuerySnap(documents.map { IDoc(it as FIRDocumentSnapshot) }, metadata.fromCache, metadata.pendingWrites)

private open class IQuery(val q: FIRQuery) : Query {
    /** A value to compare with; "nothing" has its own object in the SDK. */
    private fun v(value: Any?): Any { checkChanges(mapOf("value" to value)); return toIos(value) ?: NSNull.`null`() }

    override fun whereEqualTo(field: String, value: Any?): Query = IQuery(q.queryWhereField(checkField(field), isEqualTo = v(value)))
    override fun whereIn(field: String, values: List<Any>): Query {
        require(values.isNotEmpty()) { "An empty list to look in" }
        return IQuery(q.queryWhereField(checkField(field), `in` = values.map(::v)))
    }
    override fun whereArrayContains(field: String, value: Any): Query = IQuery(q.queryWhereField(checkField(field), arrayContains = v(value)))
    override fun whereGreaterThan(field: String, value: Any): Query = IQuery(q.queryWhereField(checkField(field), isGreaterThan = v(value)))
    override fun whereGreaterThanOrEqualTo(field: String, value: Any): Query = IQuery(q.queryWhereField(checkField(field), isGreaterThanOrEqualTo = v(value)))
    override fun whereLessThan(field: String, value: Any): Query = IQuery(q.queryWhereField(checkField(field), isLessThan = v(value)))
    override fun whereLessThanOrEqualTo(field: String, value: Any): Query = IQuery(q.queryWhereField(checkField(field), isLessThanOrEqualTo = v(value)))
    override fun orderBy(field: String, descending: Boolean): Query = IQuery(q.queryOrderedByField(checkField(field), descending))
    override fun limit(n: Long): Query { require(n > 0) { "Limit $n" }; return IQuery(q.queryLimitedTo(n)) }
    override fun limitToLast(n: Long): Query { require(n > 0) { "Limit $n" }; return IQuery(q.queryLimitedToLast(n)) }
    override suspend fun get(fromServer: Boolean): QuerySnap =
        answer<FIRQuerySnapshot> { q.getDocumentsWithSource(source(fromServer), it) }.shared()
    override fun snapshots(): Flow<QuerySnap> =
        watch<FIRQuerySnapshot> { q.addSnapshotListenerWithIncludeMetadataChanges(false, it) }.map { it.shared() }
}

private class IColl(val c: FIRCollectionReference) : IQuery(c), CollRef {
    override val id: String get() = c.collectionID
    override val path: String get() = c.path
    override fun document(id: String): DocRef { checkDocumentPath("$path/$id"); return IDocRef(c.documentWithPath(id)) }
    override fun document(): DocRef = IDocRef(c.documentWithAutoID())
    override suspend fun add(data: Map<String, Any?>): DocRef = document().also { it.set(data) }
}

private class IDocRef(val d: FIRDocumentReference) : DocRef {
    override val id: String get() = d.documentID
    override val path: String get() = d.path
    override fun collection(name: String): CollRef { checkCollectionPath("$path/$name"); return IColl(d.collectionWithPath(name)) }
    override suspend fun get(fromServer: Boolean): Doc = IDoc(answer { d.getDocumentWithSource(source(fromServer), it) })
    override fun snapshots(withMetadata: Boolean): Flow<Doc> =
        watch<FIRDocumentSnapshot> { d.addSnapshotListenerWithIncludeMetadataChanges(withMetadata, it) }.map { IDoc(it) }
    override suspend fun set(data: Map<String, Any?>, merge: Boolean) = finished { d.setData(newData(data, merge), merge, it) }
    override suspend fun update(data: Map<String, Any?>) = finished { d.updateData(changes(data), it) }
    override suspend fun delete() = finished { d.deleteDocumentWithCompletion(it) }
    override fun send(data: Map<String, Any?>, merge: Boolean, onDone: (() -> Unit)?) =
        d.setData(newData(data, merge), merge) { error -> if (error == null) onDone?.invoke() }
    override fun sendUpdate(data: Map<String, Any?>, onDone: (() -> Unit)?) =
        d.updateData(changes(data)) { error -> if (error == null) onDone?.invoke() }
    override fun sendDelete() = d.deleteDocument()
}

private val DocRef.native: FIRDocumentReference get() = (this as IDocRef).d

private class IBatch(val b: FIRWriteBatch) : Batch {
    override fun set(ref: DocRef, data: Map<String, Any?>, merge: Boolean): Batch = apply { b.setData(newData(data, merge), ref.native, merge) }
    override fun update(ref: DocRef, data: Map<String, Any?>): Batch = apply { b.updateData(changes(data), ref.native) }
    override fun delete(ref: DocRef): Batch = apply { b.deleteDocument(ref.native) }
    override suspend fun commit() = finished { b.commitWithCompletion(it) }
}

private class ITx(val t: FIRTransaction) : Tx {
    override fun get(ref: DocRef): Doc = memScoped {
        val problem = alloc<ObjCObjectVar<NSError?>>()
        val snap = t.getDocument(ref.native, problem.ptr)
        problem.value?.let { throw it.asDbException() }
        IDoc(checkNotNull(snap) { "The database gave no answer" })
    }
    override fun set(ref: DocRef, data: Map<String, Any?>, merge: Boolean): Tx = apply { t.setData(newData(data, merge), ref.native, merge) }
    override fun update(ref: DocRef, data: Map<String, Any?>): Tx = apply { t.updateData(changes(data), ref.native) }
    override fun delete(ref: DocRef): Tx = apply { t.deleteDocument(ref.native) }
}
