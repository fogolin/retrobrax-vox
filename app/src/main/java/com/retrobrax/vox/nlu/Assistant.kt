// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

/** Carries out a [Command]; returns what to say back (null = say nothing). */
fun interface CommandExecutor {
    fun execute(command: Command): String?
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
    data class Turn(val heard: String, val command: Command, val reply: String?)

    suspend fun handle(text: String): Turn {
        var command = parser.parse(text)
        if (command is Command.Unknown && command.text.isNotEmpty()) {
            command = fallbacks.firstNotNullOfOrNull { it.resolve(text, languageId) } ?: command
        }
        return Turn(text, command, executor.execute(command))
    }
}
