package com.example.data.db

/*
 * What the database refuses before anything is sent. On Android the database itself throws an exception that our code
 * catches; on iPhone the same mistake would close the app, so the iPhone app looks for it first and throws the same way.
 */

private fun parts(path: String): List<String> = path.split('/').also {
    require(it.none(String::isEmpty)) { "Invalid path: \"$path\"" }
}

/** A collection lives at an odd place of the path: "rides", "rides/id/messages". */
fun checkCollectionPath(path: String): String = path.also { require(parts(it).size % 2 == 1) { "Not a collection: \"$it\"" } }

/** A document lives at an even place of the path: "rides/id". */
fun checkDocumentPath(path: String): String = path.also { require(parts(it).size % 2 == 0) { "Not a document: \"$it\"" } }

/** A field name; dots lead into a map: "driver.name". */
fun checkField(field: String): String = field.also {
    require(field.split('.').none(String::isEmpty) && field.none { c -> c in "~*/[]" }) { "Invalid field: \"$field\"" }
}

/** A new document, or a part of one with [merge]. */
fun checkNewData(data: Map<String, Any?>, merge: Boolean) = checkMap(data, underList = false, deleteAt = if (merge) Int.MAX_VALUE else 0)

/** Changed fields of a document; the names may lead into maps. */
fun checkChanges(data: Map<String, Any?>) = data.forEach { (field, value) ->
    checkField(field)
    checkValue(value, inList = false, underList = false, deleteAt = 1)
}

/** [deleteAt]: how many levels down a field may still be removed. */
private fun checkMap(data: Map<*, *>, underList: Boolean, deleteAt: Int): Unit = data.forEach { (key, value) ->
    require(key is String && key.isNotEmpty() && !(key.startsWith("__") && key.endsWith("__"))) { "Invalid field: \"$key\"" }
    checkValue(value, inList = false, underList = underList, deleteAt = deleteAt)
}

private fun checkValue(value: Any?, inList: Boolean, underList: Boolean, deleteAt: Int) {
    when (value) {
        null, is String, is Boolean, is Int, is Long, is Float, is Double, is Enum<*>, is DbTime -> Unit
        is DeleteField -> require(!underList && deleteAt > 0) { "A field cannot be removed here" }
        is ServerTime, is Increment -> require(!underList) { "$value does not work inside lists" }
        is ArrayUnion -> { require(!underList) { "A list change inside a list" }; value.items.forEach { checkValue(it, true, true, 0) } }
        is ArrayRemove -> { require(!underList) { "A list change inside a list" }; value.items.forEach { checkValue(it, true, true, 0) } }
        is Map<*, *> -> checkMap(value, underList, deleteAt = if (deleteAt == Int.MAX_VALUE) deleteAt else 0)
        is List<*> -> { require(!inList) { "A list inside a list" }; value.forEach { checkValue(it, true, true, 0) } }
        else -> throw IllegalArgumentException("The database cannot keep a ${value::class.simpleName}")
    }
}
