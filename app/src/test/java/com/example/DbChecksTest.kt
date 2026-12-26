package com.example

import com.example.data.db.ArrayRemove
import com.example.data.db.ArrayUnion
import com.example.data.db.DbError
import com.example.data.db.DbTime
import com.example.data.db.DeleteField
import com.example.data.db.Increment
import com.example.data.db.ServerTime
import com.example.data.db.checkChanges
import com.example.data.db.checkCollectionPath
import com.example.data.db.checkDocumentPath
import com.example.data.db.checkField
import com.example.data.db.checkNewData
import com.example.data.db.nativeMap
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.UserDataReader
import com.google.firebase.firestore.model.DatabaseId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The iPhone app looks for these mistakes itself; it must refuse exactly what the database refuses on Android. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class DbChecksTest {
    private val android = UserDataReader(DatabaseId.forDatabase("p", "d"))
    private fun taken(check: () -> Unit) = runCatching(check).isSuccess

    /** What we say about [data] and what Android's own check says about it must be the same. */
    private fun likeAndroid(what: String, data: Map<String, Any?>) {
        assertEquals("$what, new", taken { android.parseSetData(nativeMap(data)) }, taken { checkNewData(data, merge = false) })
        assertEquals("$what, merged", taken { android.parseMergeData(nativeMap(data), null) }, taken { checkNewData(data, merge = true) })
        assertEquals("$what, changed", taken { android.parseUpdateData(nativeMap(data)) }, taken { checkChanges(data) })
    }

    private fun refused(what: String, check: () -> Unit) {
        try { assertThrows(IllegalArgumentException::class.java) { check() } } catch (e: AssertionError) { throw AssertionError("must be refused: $what", e) }
    }

    @Test fun paths() {
        for (p in listOf("rides", "rides/a/messages")) { checkCollectionPath(p); refused(p) { checkDocumentPath(p) } }
        for (p in listOf("rides/a", "rides/a/messages/b")) { checkDocumentPath(p); refused(p) { checkCollectionPath(p) } }
        for (p in listOf("", "/", "rides/", "/rides", "rides//messages")) {
            refused("collection $p") { checkCollectionPath(p) }
            refused("document $p") { checkDocumentPath(p) }
        }
    }

    /** The same names go to Android's own check, so the two cannot drift apart. */
    @Test fun fieldNamesLikeAndroid() {
        val android = FieldPath::class.java.getDeclaredMethod("fromDotSeparatedPath", String::class.java).apply { isAccessible = true }
        for (f in listOf("name", "driver.name", "a.b.c", "id-with_Signs1", "", ".", "a.", ".a", "a..b", "a/b", "a*", "~a", "a[0]", "имя", "a b")) {
            val androidTakes = runCatching { android.invoke(null, f) }.isSuccess
            assertEquals("field \"$f\"", androidTakes, runCatching { checkField(f) }.isSuccess)
        }
    }

    @Test fun ordinaryDataIsTaken() {
        val data = mapOf(
            "text" to "a", "nothing" to null, "yes" to true, "int" to 1, "long" to 2L, "price" to 1.5, "float" to 1.5f,
            "time" to ServerTime, "at" to DbTime.ofMillis(5), "more" to Increment(1), "ids" to ArrayUnion(listOf("a", 1)), "gone" to ArrayRemove(listOf("a")),
            "list" to listOf("a", mapOf("name" to "b", "inner" to listOf(1, 2))), "map" to mapOf("k" to mapOf("time" to ServerTime))
        )
        data.forEach { (name, value) -> likeAndroid(name, mapOf(name to value)) }
        likeAndroid("all together", data)
        checkNewData(data, merge = false)
        checkNewData(data, merge = true)
        checkChanges(data + mapOf("driver.name" to "a", "old" to DeleteField))
        checkNewData(mapOf("old" to DeleteField, "map" to mapOf("old" to DeleteField)), merge = true)
    }

    @Test fun mistakesAreRefused() {
        for ((what, value) in listOf(
            "list in list" to listOf(listOf(1)), "server time in list" to listOf(ServerTime), "server time under a list" to listOf(mapOf("t" to ServerTime)),
            "removal in list" to listOf(DeleteField), "number change in list" to listOf(Increment(1)), "list inside a list change" to ArrayUnion(listOf(listOf(1))),
            "a set" to setOf(1), "a letter" to 'a', "a map with number names" to mapOf(1 to 2), "an empty name" to mapOf("" to 2), "a reserved name" to mapOf("__id__" to 2)
        )) {
            likeAndroid(what, mapOf("v" to value))
            refused("$what, new") { checkNewData(mapOf("v" to value), merge = false) }
            refused("$what, merged") { checkNewData(mapOf("v" to value), merge = true) }
            refused("$what, changed") { checkChanges(mapOf("v" to value)) }
        }
        likeAndroid("removal", mapOf("v" to DeleteField))
        likeAndroid("removal deep", mapOf("v" to mapOf("a" to DeleteField)))
        likeAndroid("a dot in the name", mapOf("a.b" to 1))
        refused("removal in a new document") { checkNewData(mapOf("v" to DeleteField), merge = false) }
        refused("removal deep in changes") { checkChanges(mapOf("v" to mapOf("a" to DeleteField))) }
        refused("a bad name in changes") { checkChanges(mapOf("a..b" to 1)) }
    }

    /** The iPhone turns the database's number into our name by its place in the list. */
    @Test fun errorNumbersMatchTheDatabase() {
        assertEquals(FirebaseFirestoreException.Code.entries.map { it.name to it.value() }, DbError.entries.map { it.name to it.ordinal })
    }
}
