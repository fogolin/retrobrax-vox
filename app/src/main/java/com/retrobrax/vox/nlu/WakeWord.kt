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

/** Reads the one string field Vosk's result JSON carries (`text` or `partial`). */
object VoskJson {
    private val FIELD = Regex("\"(text|partial)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")

    fun text(json: String?): String {
        val m = json?.let(FIELD::find) ?: return ""
        return m.groupValues[2].replace(Regex("\\\\(.)"), "$1").trim()
    }
}
