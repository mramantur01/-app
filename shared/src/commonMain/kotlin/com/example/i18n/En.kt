package com.example.i18n

import com.example.util.concurrentMap

/** Turns a Russian text, with its values already put in, into English. Unknown texts stay as they are. */
internal object En {
    private val exact = HashMap<String, String>()
    private val patterns = ArrayList<Triple<String, Regex, String>>()
    private val cache = concurrentMap<String, String>()
    private val slot = Regex("\\{(\\d)\\}")

    init {
        val withValues = ArrayList<Pair<String, String>>()
        for (part in EnglishPairs) {
            for (i in part.indices step 2) {
                if (slot.containsMatchIn(part[i])) withValues += part[i] to part[i + 1] else exact[part[i]] = part[i + 1]
            }
        }
        // The text with the most fixed letters is tried first, so "$m мин" cannot take over a longer phrase.
        for ((ru, en) in withValues.sortedByDescending { slot.replace(it.first, "").length }) {
            val pieces = ru.split(slot)
            val longest = pieces.maxBy { it.length }
            val regex = Regex(pieces.joinToString("(.*?)") { if (it.isEmpty()) "" else Regex.escape(it) }, RegexOption.DOT_MATCHES_ALL)
            patterns += Triple(longest, regex, en)
        }
    }

    fun of(ru: String): String = exact[ru] ?: cache[ru] ?: translate(ru).also { if (cache.size < 500) cache[ru] = it }

    private fun translate(ru: String): String {
        for ((mark, regex, en) in patterns) {
            if (!ru.contains(mark)) continue
            val found = regex.matchEntire(ru) ?: continue
            return slot.replace(en) { m -> found.groupValues[m.groupValues[1].toInt()].let { exact[it] ?: it } }
        }
        return ru
    }
}
