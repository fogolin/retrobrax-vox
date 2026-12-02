// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

import com.retrobrax.vox.lang.Languages
import kotlin.math.max

/**
 * Finds the installed app the user meant, tolerating mishearing ("uaze" → Waze)
 * and spoken names that differ from the label ("configurações" → Settings,
 * through each language's aliases).
 */
object AppMatcher {
    data class Candidate<T>(val label: String, val value: T)

    /** Below this score nothing is a match (1.0 = same name). */
    const val THRESHOLD = 0.7
    private const val SAME_WORDS = 0.9

    fun <T> best(
        spoken: String,
        candidates: List<Candidate<T>>,
        aliases: Map<String, String> = Languages.appAliases,
    ): T? {
        val query = TextNormalizer.fold(spoken)
        if (query.isEmpty()) return null
        val queries = listOfNotNull(query, aliases[query])
        return candidates
            .map { c -> c to queries.maxOf { q -> score(q, TextNormalizer.fold(c.label)) } }
            .filter { (_, s) -> s >= THRESHOLD }
            .maxByOrNull { (_, s) -> s }
            ?.first?.value
    }

    /** 1.0 equal; 0.9 when one name's words are all in the other ("maps" / "google maps"); else edit similarity. */
    internal fun score(a: String, b: String): Double {
        if (a == b) return 1.0
        val wa = a.split(' ').toSet()
        val wb = b.split(' ').toSet()
        if (wb.containsAll(wa) || wa.containsAll(wb)) return SAME_WORDS
        return 1.0 - levenshtein(a, b).toDouble() / max(a.length, b.length)
    }

    internal fun levenshtein(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            prev = cur.also { cur = prev }
        }
        return prev[b.length]
    }
}
