// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

import com.retrobrax.vox.lang.Languages
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AssistantTest {
    private val executed = mutableListOf<Command>()
    private val executor = CommandExecutor { c -> executed += c; if (c is Command.Unknown) "?" else null }
    private val parser = CommandParser(listOf(Languages.PT_BR))

    @Test fun rules_first() = runBlocking {
        var asked = false
        val assistant = Assistant(parser, executor, "pt-BR", listOf(CommandFallback { _, _ -> asked = true; null }))
        val turn = assistant.handle("pausa")
        assertEquals(Command.Pause, turn.command)
        assertNull(turn.reply)
        assertEquals(false, asked)
    }

    @Test fun fallback_only_for_unknown_text() = runBlocking {
        val seen = mutableListOf<Pair<String, String>>()
        val fallback = CommandFallback { text, lang -> seen += text to lang; Command.Next }
        val assistant = Assistant(parser, executor, "pt-BR", listOf(fallback))

        assertEquals(Command.Next, assistant.handle("pula essa aí").command)
        assertEquals(listOf("pula essa aí" to "pt-BR"), seen)

        // Silence never reaches a fallback.
        assertEquals(Command.Unknown(""), assistant.handle("").command)
        assertEquals(1, seen.size)
    }

    @Test fun unknown_without_fallback() = runBlocking {
        val turn = Assistant(parser, executor, "pt-BR").handle("qual a previsão do tempo")
        assertEquals(Command.Unknown("qual a previsão do tempo"), turn.command)
        assertEquals("?", turn.reply)
        assertEquals(listOf<Command>(turn.command), executed)
    }
}
