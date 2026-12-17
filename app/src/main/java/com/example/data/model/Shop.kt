package com.example.data.model

/** [left] is how many the venue has; the app never lets the cart hold more. */
data class MenuItem(val name: String, val priceSom: Int, val left: Int = 99)

/** A cafe, shop or pharmacy the owner added in the web panel. [kind] is one of the food page kinds. */
data class Shop(
    val id: String,
    val name: String,
    val kind: String,
    val city: String,
    val address: String = "",
    val hours: String = "",
    val menu: List<MenuItem> = emptyList(),
    /** The venue marked on the map; null until it does. */
    val point: GeoPoint? = null
) {
    /** What the courier reads as "where to buy". */
    val label: String get() = listOf(name, address).filter { it.isNotBlank() }.joinToString(", ")
}

object ShopCart {
    /** "Лагман ×2, Самса ×1" in menu order; [counts] is item index to quantity. */
    fun items(shop: Shop, counts: Map<Int, Int>): String =
        shop.menu.withIndex().mapNotNull { (i, m) -> counts[i]?.takeIf { it > 0 }?.let { "${m.name} ×$it" } }.joinToString(", ")

    fun totalSom(shop: Shop, counts: Map<Int, Int>): Int =
        shop.menu.withIndex().sumOf { (i, m) -> m.priceSom * (counts[i] ?: 0).coerceAtLeast(0) }

    /** The courier's note holds only this much. */
    const val MAX_ITEMS_TEXT = 400

    /** Shops of one kind whose name or menu mentions [query]. */
    fun find(shops: List<Shop>, kind: String, query: String): List<Shop> {
        val q = query.trim()
        return shops.filter { s ->
            s.kind == kind && (q.isEmpty() || s.name.contains(q, true) || s.menu.any { it.name.contains(q, true) })
        }
    }
}
