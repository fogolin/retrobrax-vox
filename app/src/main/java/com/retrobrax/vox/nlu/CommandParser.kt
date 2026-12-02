// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

import com.retrobrax.vox.lang.LanguagePack
import com.retrobrax.vox.lang.Languages

/**
 * Text → [Command] with each language's deterministic rules, offline.
 * At run time it gets the active language only; the default (every language,
 * in [Languages.all] order) is what the tests use.
 */
class CommandParser(private val languages: List<LanguagePack> = Languages.all) {

    fun parse(text: String): Command {
        val utterance = Utterance.of(text)
        if (utterance.isEmpty()) return Command.Unknown("")
        return languages.firstNotNullOfOrNull { it.rules.match(utterance) } ?: Command.Unknown(text.trim())
    }
}
