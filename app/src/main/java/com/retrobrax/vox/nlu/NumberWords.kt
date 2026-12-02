// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

/**
 * Spoken numbers up to the hundreds, for one language ("vinte e cinco",
 * "thirty", "one hundred", or digits), plus words for the top and bottom of a
 * scale ("máximo", "max"). All words are folded. [suffixes] ("por cento") may
 * follow a level and are dropped.
 */
class NumberWords(
    private val values: Map<String, Int>,
    private val hundred: Set<String>,
    private val connectors: Set<String>,
    suffixes: List<String>,
    private val maximum: Set<String>,
    private val minimum: Set<String>,
) {
    private val suffix = suffixes.joinToString("|") { Regex.escape(it) }.takeIf { it.isNotEmpty() }
        ?.let { Regex("(?: (?:$it))+$") }

    /** A level from 0 to 100, or null when [folded] isn't a number or a max/min word. */
    fun level(folded: String): Int? {
        val bare = suffix?.replace(" $folded", "")?.trim() ?: folded
        val words = bare.split(' ').filter { it.isNotEmpty() && it !in connectors }
        if (words.size == 1) {
            if (words[0] in maximum) return 100
            if (words[0] in minimum) return 0
        }
        return parse(words)?.coerceIn(0, 100)
    }

    fun parse(folded: String): Int? = parse(folded.split(' ').filter { it.isNotEmpty() && it !in connectors })

    private fun parse(words: List<String>): Int? {
        if (words.isEmpty()) return null
        var total = 0
        for (w in words) {
            total = when {
                w.all(Char::isDigit) && w.length <= 4 -> total + w.toInt()
                w in hundred -> if (total == 0) 100 else total * 100
                else -> total + (values[w] ?: return null)
            }
        }
        return total
    }
}
