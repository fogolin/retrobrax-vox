// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

import java.text.Normalizer
import java.util.Locale

/**
 * An utterance in two aligned forms:
 * - [clean]: lowercase, punctuation turned into spaces, single spaces, accents kept;
 * - [folded]: [clean] with accents removed ("legião" → "legiao").
 *
 * Both have the same length, character for character, so a rule can match on
 * [folded] (no accent variants to spell out) and still hand back the words of
 * [clean] for replies and searches.
 */
class Utterance private constructor(val raw: String, val clean: String, val folded: String) {

    /** The part of the utterance in [range] (indices into [clean] / [folded]). */
    fun slice(range: IntRange): Utterance =
        Utterance(raw, clean.substring(range).trim(), folded.substring(range).trim())

    fun isEmpty() = clean.isEmpty()

    companion object {
        fun of(raw: String): Utterance {
            val clean = TextNormalizer.clean(raw)
            return Utterance(raw, clean, TextNormalizer.foldAligned(clean))
        }
    }
}

object TextNormalizer {
    private val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")
    private val MARKS = Regex("\\p{Mn}+")

    /** Below this it is plain ASCII: nothing to strip. A whole music library goes through here. */
    private const val FIRST_ACCENTED = 0x80

    fun clean(text: String): String =
        text.lowercase(Locale.ROOT).replace(NOT_WORD, " ").trim()

    /** [clean] then accents removed: the form every comparison uses. */
    fun fold(text: String): String = foldAligned(clean(text))

    /** Removes accents one character at a time, so the result keeps the input's length. */
    internal fun foldAligned(text: String): String = buildString(text.length) {
        for (c in text) {
            if (c.code < FIRST_ACCENTED) {
                append(c)
                continue
            }
            val stripped = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).replace(MARKS, "")
            append(if (stripped.length == 1) stripped[0] else c)
        }
    }
}
