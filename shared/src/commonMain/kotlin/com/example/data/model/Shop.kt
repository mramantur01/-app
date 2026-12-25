package com.example.data.model

import com.example.util.pad2
import kotlin.math.roundToLong

/** [left] is how many the venue has; the app never lets the cart hold more. */
data class MenuItem(
    val name: String,
    val priceSom: Int,
    val left: Int = 99,
    val desc: String = "",
    /** "Хит", "Острое", "Новинка", "Без мяса". */
    val tags: List<String> = emptyList(),
    /** A small JPEG as base64; empty when the venue gave none. */
    val photo: String = ""
)

/** A code the venue hands out: percent off until [untilMs] (0 means no end date). */
data class Promo(val code: String, val percent: Int, val untilMs: Long)

/** Dishes (by name) that are cheaper together. */
data class Combo(val names: List<String>, val percent: Int)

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
    val loyaltyPercent: Int = 0,
    /** Smallest food sum for an order; 0 means none. */
    val minOrderSom: Int = 0,
    /** Closed by the venue until this moment; 0 or past means not paused. */
    val pausedUntilMs: Long = 0,
    /** "HH:MM" opening hours on weekdays and on Saturday and Sunday; blank means all day. */
    val openFrom: String = "",
    val openTo: String = "",
    val weekendFrom: String = "",
    val weekendTo: String = "",
    val promos: List<Promo> = emptyList(),
    val combos: List<Combo> = emptyList()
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
    /** The cart that repeats an earlier order ("Лагман ×2, Чай ×1"): menu index to quantity, only for dishes still on the menu. */
    fun repeatCounts(shop: Shop, items: String): Map<Int, Int> {
        val out = linkedMapOf<Int, Int>()
        for (part in items.split(", ")) {
            val at = part.lastIndexOf(" ×")
            if (at <= 0) continue
            val n = part.substring(at + 2).toIntOrNull() ?: continue
            val i = shop.menu.indexOfFirst { it.name == part.substring(0, at) }
            if (i >= 0 && n > 0) out[i] = n.coerceAtMost(shop.menu[i].left.coerceAtMost(20))
        }
        return out
    }

    enum class Kind { COMEBACK, LOYALTY, PROMO, COMBO }

    data class Offer(val kind: Kind, val percent: Int, val som: Int) {
        val comeback: Boolean get() = kind == Kind.COMEBACK
    }

    private fun minutes(hhmm: String): Int? {
        val p = hhmm.split(":")
        if (p.size != 2) return null
        val h = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    /**
     * Null when the venue takes orders now. Otherwise "HH:MM" it opens, or "" when that is not known.
     * [weekend] is Saturday or Sunday; [minuteOfDay] counts from midnight.
     */
    fun closedUntil(shop: Shop, nowMs: Long, weekend: Boolean, minuteOfDay: Int): String? {
        if (shop.pausedUntilMs > nowMs) return ""
        val from = minutes(if (weekend) shop.weekendFrom else shop.openFrom) ?: return null
        val to = minutes(if (weekend) shop.weekendTo else shop.openTo) ?: return null
        if (from == to) return null
        val open = if (from < to) minuteOfDay in from until to else minuteOfDay >= from || minuteOfDay < to
        return if (open) null else (from / 60).pad2() + ":" + (from % 60).pad2()
    }

    /** True when [code] is one of the venue's codes and has not ended. */
    fun promoOk(shop: Shop, code: String, nowMs: Long): Boolean =
        code.isNotBlank() && shop.promos.any { it.code.equals(code.trim(), true) && (it.untilMs == 0L || nowMs <= it.untilMs) }

    /** The one discount that applies to this cart: the biggest of the venue's offers, the code and the combos. */
    fun best(shop: Shop, counts: Map<Int, Int>, delivered: Int, lastAtMs: Long, nowMs: Long, code: String): Offer? {
        val goods = totalSom(shop, counts)
        var best = offer(shop, goods, delivered, lastAtMs, nowMs)
        fun take(o: Offer) { val b = best; if (o.som > 0 && (b == null || o.som > b.som)) best = o }
        if (promoOk(shop, code, nowMs)) shop.promos.first { it.code.equals(code.trim(), true) }.let { take(Offer(Kind.PROMO, it.percent, goods * it.percent / 100)) }
        for (c in shop.combos) {
            val idx = c.names.map { n -> shop.menu.indexOfFirst { it.name == n } }
            if (idx.size < 2 || idx.any { it < 0 || (counts[it] ?: 0) <= 0 }) continue
            val sets = idx.minOf { counts[it] ?: 0 }
            take(Offer(Kind.COMBO, c.percent, idx.sumOf { shop.menu[it].priceSom } * sets * c.percent / 100))
        }
        return best
    }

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
        return Offer(if (comeback >= loyalty) Kind.COMEBACK else Kind.LOYALTY, percent, goodsSom * percent / 100)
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

    fun km(from: GeoPoint, to: GeoPoint): Double = (KgGeoCatalog.straightKm(from, to) * 1.3 * 10).roundToLong() / 10.0

    fun feeSom(km: Double): Int = BASE_SOM + kotlin.math.ceil((km - FREE_KM).coerceAtLeast(0.0)).toInt() * SOM_PER_KM

    /** Cooking plus the road at city speed, rounded up to five minutes. */
    fun minutes(km: Double): Int = kotlin.math.ceil((COOKING_MIN + km / 0.4) / 5).toInt() * 5
}
