// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

/**
 * Carries out a [Command]; returns what to say back (null = say nothing). Suspends: some
 * commands read a lot first (the music library), off the main thread.
 */
fun interface CommandExecutor {
    suspend fun execute(command: Command): String?
}

/**
 * Resolves what the offline rules didn't understand. The extension point for
 * future online or paid features (an LLM, cloud search): the offline path
 * never waits on one, and there is none today (docs/ARCHITECTURE.md).
 */
fun interface CommandFallback {
    suspend fun resolve(text: String, languageId: String): Command?
}

/** One turn: recognized text → command → action → reply. No Android in here. */
class Assistant(
    private val parser: CommandParser,
    private val executor: CommandExecutor,
    private val languageId: String,
    private val fallbacks: List<CommandFallback> = emptyList(),
) {
    /** [heard] is the hypothesis the command came from (the best one when none parsed). */
    data class Turn(val heard: String, val command: Command, val reply: String?)

    suspend fun handle(text: String): Turn = handle(listOf(text))

    /**
     * [hypotheses]: the recognizer's guesses, best first. The first one the rules
     * understand wins: the small models often put the right words second
     * ("modo" before "mudo"). Fallbacks see only the best guess, and only when
     * no guess parsed.
     */
    suspend fun handle(hypotheses: List<String>): Turn {
        val best = hypotheses.firstOrNull().orEmpty()
        val understood = hypotheses.asSequence().map { it to parser.parse(it) }.firstOrNull { it.second !is Command.Unknown }
        val heard = understood?.first ?: best
        var command = understood?.second ?: parser.parse(best)
        if (command is Command.Unknown && command.text.isNotEmpty()) {
            command = fallbacks.firstNotNullOfOrNull { it.resolve(best, languageId) } ?: command
        }
        return Turn(heard, command, executor.execute(command))
    }
}
