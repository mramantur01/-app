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
    val point: GeoPoint? = null,
    /** The venue's own offers; 0 means off. */
    val comebackPercent: Int = 0,
    val loyaltyEvery: Int = 0,
    val loyaltyPercent: Int = 0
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

    /** A discount the venue gives this customer: name of the offer and som off. The bigger offer wins; they do not add up. */
    data class Offer(val comeback: Boolean, val percent: Int, val som: Int)

    /**
     * [delivered] and [lastAtMs] come from this customer's delivered orders at this venue.
     * Come back: nothing ordered for 30 days. Loyalty: every Nth order.
     */
    fun offer(shop: Shop, goodsSom: Int, delivered: Int, lastAtMs: Long, nowMs: Long): Offer? {
        if (goodsSom <= 0) return null
        val comeback = if (shop.comebackPercent > 0 && delivered > 0 && nowMs - lastAtMs > 30L * 24 * 3600 * 1000) shop.comebackPercent else 0
        val loyalty = if (shop.loyaltyEvery > 0 && shop.loyaltyPercent > 0 && (delivered + 1) % shop.loyaltyEvery == 0) shop.loyaltyPercent else 0
        val percent = maxOf(comeback, loyalty)
        if (percent <= 0) return null
        return Offer(comeback >= loyalty, percent, goodsSom * percent / 100)
    }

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

/** Road distance and price of bringing an order: 150 som up to 3 km, then 20 som for each next km. */
object Delivery {
    const val BASE_SOM = 150
    private const val FREE_KM = 3.0
    private const val SOM_PER_KM = 20
    private const val COOKING_MIN = 20

    fun km(from: GeoPoint, to: GeoPoint): Double = Math.round(KgGeoCatalog.straightKm(from, to) * 1.3 * 10) / 10.0

    fun feeSom(km: Double): Int = BASE_SOM + kotlin.math.ceil((km - FREE_KM).coerceAtLeast(0.0)).toInt() * SOM_PER_KM

    /** Cooking plus the road at city speed, rounded up to five minutes. */
    fun minutes(km: Double): Int = kotlin.math.ceil((COOKING_MIN + km / 0.4) / 5).toInt() * 5
}
