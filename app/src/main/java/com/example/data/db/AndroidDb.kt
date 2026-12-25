package com.example.data.db

import android.content.Context
import com.example.R
import com.example.data.firebase.Doc
import com.example.data.firebase.SnapDoc
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.google.firebase.firestore.Query as FsQuery

/** The shared [Db] over the Firebase Android SDK: the same calls the app made before. */
class AndroidDb(val firestore: FirebaseFirestore) : Db {
    override fun collection(path: String): CollRef = AColl(firestore.collection(path))
    override fun document(path: String): DocRef = ADoc(firestore.document(path))
    override fun batch(): Batch = ABatch(firestore.batch())
    override suspend fun <T> runTransaction(block: (Tx) -> T): T = firestore.runTransaction { t -> block(ATx(t)) }.await()
    override fun errorOf(e: Throwable): DbError? =
        (e as? FirebaseFirestoreException)?.code?.let { code -> DbError.entries.firstOrNull { it.name == code.name } }
    override fun report(e: Throwable, operation: com.example.data.firebase.OperationType, path: String?) {
        com.example.data.firebase.handleFirestoreError(e, operation, path)
    }

    companion object {
        @Volatile private var instance: AndroidDb? = null

        /** The app's one database (its id is in strings.xml). */
        fun of(context: Context): AndroidDb = instance ?: synchronized(this) {
            instance ?: AndroidDb(
                FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
            ).also { instance = it }
        }

        /** The signed-in user's id, or null. */
        val uid: () -> String? = { Firebase.auth.currentUser?.uid }
    }
}

/** Shared values -> what the Android SDK writes. */
fun toNative(v: Any?): Any? = when (v) {
    is ServerTime -> FieldValue.serverTimestamp()
    is Increment -> FieldValue.increment(v.by)
    is ArrayUnion -> FieldValue.arrayUnion(*v.items.map(::toNative).toTypedArray())
    is ArrayRemove -> FieldValue.arrayRemove(*v.items.map(::toNative).toTypedArray())
    is DeleteField -> FieldValue.delete()
    is DbTime -> Timestamp(v.seconds, v.nanos)
    is Map<*, *> -> v.entries.associate { (k, x) -> k to toNative(x) }
    is List<*> -> v.map(::toNative)
    else -> v
}

fun nativeMap(data: Map<String, Any?>): Map<String, Any?> = data.mapValues { toNative(it.value) }

/** What the Android SDK reads -> shared values (times inside maps and lists become [DbTime]). */
fun fromNative(v: Any?): Any? = when (v) {
    is Timestamp -> DbTime(v.seconds, v.nanoseconds)
    is Map<*, *> -> v.entries.associate { (k, x) -> k to fromNative(x) }
    is List<*> -> v.map(::fromNative)
    else -> v
}

internal fun QuerySnapshot.shared(): QuerySnap =
    QuerySnap(documents.map { SnapDoc(it) }, metadata.isFromCache, metadata.hasPendingWrites())

internal open class AQuery(val q: FsQuery) : Query {
    override fun whereEqualTo(field: String, value: Any?): Query = AQuery(q.whereEqualTo(field, toNative(value)))
    override fun whereIn(field: String, values: List<Any>): Query = AQuery(q.whereIn(field, values.map { toNative(it) }))
    override fun whereArrayContains(field: String, value: Any): Query = AQuery(q.whereArrayContains(field, toNative(value)!!))
    override fun whereGreaterThan(field: String, value: Any): Query = AQuery(q.whereGreaterThan(field, toNative(value)!!))
    override fun whereGreaterThanOrEqualTo(field: String, value: Any): Query = AQuery(q.whereGreaterThanOrEqualTo(field, toNative(value)!!))
    override fun whereLessThan(field: String, value: Any): Query = AQuery(q.whereLessThan(field, toNative(value)!!))
    override fun whereLessThanOrEqualTo(field: String, value: Any): Query = AQuery(q.whereLessThanOrEqualTo(field, toNative(value)!!))
    override fun orderBy(field: String, descending: Boolean): Query =
        AQuery(q.orderBy(field, if (descending) FsQuery.Direction.DESCENDING else FsQuery.Direction.ASCENDING))
    override fun limit(n: Long): Query = AQuery(q.limit(n))
    override fun limitToLast(n: Long): Query = AQuery(q.limitToLast(n))
    override suspend fun get(fromServer: Boolean): QuerySnap = (if (fromServer) q.get(Source.SERVER) else q.get()).await().shared()
    override fun snapshots(): Flow<QuerySnap> = q.snapshots().map { it.shared() }
}

internal class AColl(val c: CollectionReference) : AQuery(c), CollRef {
    override val id: String get() = c.id
    override val path: String get() = c.path
    override fun document(id: String): DocRef = ADoc(c.document(id))
    override fun document(): DocRef = ADoc(c.document())
    override suspend fun add(data: Map<String, Any?>): DocRef = ADoc(c.add(nativeMap(data)).await())
}

class ADoc(val d: DocumentReference) : DocRef {
    override val id: String get() = d.id
    override val path: String get() = d.path
    override fun collection(name: String): CollRef = AColl(d.collection(name))
    override suspend fun get(fromServer: Boolean): Doc = SnapDoc((if (fromServer) d.get(Source.SERVER) else d.get()).await())
    override fun snapshots(withMetadata: Boolean): Flow<Doc> =
        d.snapshots(if (withMetadata) MetadataChanges.INCLUDE else MetadataChanges.EXCLUDE).map { SnapDoc(it) }
    override suspend fun set(data: Map<String, Any?>, merge: Boolean) {
        if (merge) d.set(nativeMap(data), SetOptions.merge()).await() else d.set(nativeMap(data)).await()
    }
    override suspend fun update(data: Map<String, Any?>) { d.update(nativeMap(data)).await() }
    override suspend fun delete() { d.delete().await() }
    override fun send(data: Map<String, Any?>, merge: Boolean, onDone: (() -> Unit)?) {
        val task = if (merge) d.set(nativeMap(data), SetOptions.merge()) else d.set(nativeMap(data))
        if (onDone != null) task.addOnSuccessListener { onDone() }
    }
    override fun sendUpdate(data: Map<String, Any?>, onDone: (() -> Unit)?) {
        val task = d.update(nativeMap(data))
        if (onDone != null) task.addOnSuccessListener { onDone() }
    }
    override fun sendDelete() { d.delete() }
}

private val DocRef.native: DocumentReference get() = (this as ADoc).d

internal class ABatch(val b: WriteBatch) : Batch {
    override fun set(ref: DocRef, data: Map<String, Any?>, merge: Boolean): Batch = apply {
        if (merge) b.set(ref.native, nativeMap(data), SetOptions.merge()) else b.set(ref.native, nativeMap(data))
    }
    override fun update(ref: DocRef, data: Map<String, Any?>): Batch = apply { b.update(ref.native, nativeMap(data)) }
    override fun delete(ref: DocRef): Batch = apply { b.delete(ref.native) }
    override suspend fun commit() { b.commit().await() }
}

internal class ATx(val t: Transaction) : Tx {
    override fun get(ref: DocRef): Doc = SnapDoc(t.get(ref.native))
    override fun set(ref: DocRef, data: Map<String, Any?>, merge: Boolean): Tx = apply {
        if (merge) t.set(ref.native, nativeMap(data), SetOptions.merge()) else t.set(ref.native, nativeMap(data))
    }
    override fun update(ref: DocRef, data: Map<String, Any?>): Tx = apply { t.update(ref.native, nativeMap(data)) }
    override fun delete(ref: DocRef): Tx = apply { t.delete(ref.native) }
}
