// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

/**
 * "Hey Vox" detection on top of a grammar-restricted recognizer: the
 * recognizer only knows the wake phrases and "[unk]", so a phrase showing up
 * in its output is the trigger.
 */
class WakeWord(phrases: List<String>) {
    // The grammar must spell words exactly as the model's vocabulary does (accents
    // included); detection compares folded text.
    private val spoken = phrases.map(TextNormalizer::clean).filter(String::isNotEmpty)
    private val folded = spoken.map(TextNormalizer::fold)

    init {
        require(spoken.isNotEmpty()) { "no wake phrase" }
    }

    /** Vosk grammar JSON: the wake phrases plus "[unk]" for everything else. */
    val grammarJson: String =
        (spoken + UNKNOWN).joinToString(",", "[", "]") { "\"$it\"" }

    /** True when [recognized] (Vosk text, partial or final) contains a wake phrase as whole words. */
    fun heardIn(recognized: String): Boolean {
        val text = " ${TextNormalizer.fold(recognized)} "
        return folded.any { text.contains(" $it ") }
    }

    private companion object {
        const val UNKNOWN = "[unk]"
    }
}

/**
 * Reads the text out of Vosk's result JSON: `text`, `partial`, or with
 * `setMaxAlternatives` one `text` per alternative, best first.
 */
object VoskJson {
    private val FIELD = Regex("\"(text|partial)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    private val ESCAPE = Regex("\\\\(.)")

    /** The first (best) text; empty when there is none. */
    fun text(json: String?): String = json?.let(FIELD::find)?.let(::unescape).orEmpty()

    /** Every non-empty text, best first, without repeats. */
    fun texts(json: String?): List<String> =
        json?.let { FIELD.findAll(it).map(::unescape).filter(String::isNotEmpty).distinct().toList() }.orEmpty()

    private fun unescape(m: MatchResult) = m.groupValues[2].replace(ESCAPE, "$1").trim()
}
