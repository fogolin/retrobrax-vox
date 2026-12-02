// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

/**
 * One language's grammar: filler words to drop ("por favor", "please") and an
 * ordered list of rules. Patterns are written against folded text (lowercase,
 * no accents, single spaces) and anchored; the first rule that returns a
 * command wins, so specific rules go before general ones.
 */
class RuleSet(
    fillerPrefixes: List<String>,
    fillerSuffixes: List<String>,
    val rules: List<Rule>,
) {
    private val prefix = fillers(fillerPrefixes)?.let { Regex("^(?:(?:$it) )+") }
    private val suffix = fillers(fillerSuffixes)?.let { Regex("(?: (?:$it))+$") }

    /** Drops leading and trailing filler words, keeping at least one word. */
    fun strip(utterance: Utterance): Utterance {
        var u = utterance
        prefix?.find(u.folded)?.let { m -> if (m.range.last + 1 < u.folded.length) u = u.slice(m.range.last + 1 until u.folded.length) }
        suffix?.find(u.folded)?.let { m -> if (m.range.first > 0) u = u.slice(0 until m.range.first) }
        return u
    }

    fun match(utterance: Utterance): Command? {
        val u = strip(utterance)
        return rules.firstNotNullOfOrNull { it.match(u) }
    }

    private fun fillers(words: List<String>): String? =
        words.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }.ifEmpty { null }
}

fun interface Rule {
    fun match(utterance: Utterance): Command?
}

/** Captured slots of a [pattern] match. */
class Slots(private val utterance: Utterance, private val match: MatchResult) {
    /** The words of group [name] as spoken (accents kept). */
    fun text(name: String): String = range(name)?.let { utterance.clean.substring(it).trim() }.orEmpty()

    /** The words of group [name], folded. */
    fun folded(name: String): String = range(name)?.let { utterance.folded.substring(it).trim() }.orEmpty()

    private fun range(name: String): IntRange? = match.groups[name]?.range
}

/** A rule from a regex on the folded text; [build] may return null to let later rules try. */
fun pattern(regex: String, build: (Slots) -> Command?): Rule {
    val compiled = Regex(regex)
    return Rule { u -> compiled.matchEntire(u.folded)?.let { build(Slots(u, it)) } }
}

/** A rule that maps any of [phrases] (regex alternatives, folded) to [command]. */
fun phrases(command: Command, vararg phrases: String): Rule =
    pattern("(?:${phrases.joinToString("|")})") { command }
