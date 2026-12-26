// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.bench

import com.retrobrax.vox.lang.Languages
import com.retrobrax.vox.lang.PtBr
import com.retrobrax.vox.nlu.AppMatcher
import com.retrobrax.vox.nlu.Command
import com.retrobrax.vox.nlu.CommandParser
import com.retrobrax.vox.nlu.MusicMatcher
import com.retrobrax.vox.nlu.TextNormalizer
import com.retrobrax.vox.nlu.Track
import com.retrobrax.vox.nlu.WakeWord

/** [NOTHING]: Vox would say it didn't understand. [WRONG]: it would do something else, which is worse. */
enum class Verdict { RIGHT, WRONG, NOTHING }

/** Judges what a recognizer wrote as Vox would act on it: its rules, its app names, a small music library. */
object Judge {
    private val parser = CommandParser(Languages.all)
    private val wake = WakeWord(PtBr.wakePhrases)

    private val apps = listOf("Waze", "Spotify", "Deezer", "YouTube", "Maps", "AUX", "Front Camera", "360 Panorama", "Settings", "Chrome", "Phone")
        .map { AppMatcher.Candidate(it, it) }

    /** One song an artist, so that an artist's name alone has one answer; the last ones are there to be mistaken for. */
    private val songs = listOf(
        "Tempo Perdido" to "Legião Urbana", "Oceano" to "Djavan", "Enter Sandman" to "Metallica",
        "Garota de Ipanema" to "Tom Jobim", "Primeiros Erros" to "Capital Inicial", "Yellow" to "Coldplay",
        "Epitáfio" to "Titãs", "Lança Perfume" to "Rita Lee", "Velha Infância" to "Tribalistas",
    ).map { (title, artist) -> Track(title, artist, title) }

    fun judge(want: String, guesses: List<String>): Verdict {
        // The wake phrase isn't a command: right when it was written as such.
        if (wake.heardIn(want)) return if (guesses.any(wake::heardIn)) Verdict.RIGHT else Verdict.NOTHING
        val command = guesses.map(parser::parse).firstOrNull { it !is Command.Unknown } ?: return Verdict.NOTHING
        val done = outcome(command) ?: return Verdict.NOTHING
        return if (done == outcome(parser.parse(want))) Verdict.RIGHT else Verdict.WRONG
    }

    /** What would happen, the same for two ways of writing it; null when Vox would find no such app or song. */
    private fun outcome(command: Command): String? = when (command) {
        is Command.OpenApp -> AppMatcher.best(command.name, apps)?.let { "app $it" }
        is Command.PlaySearch -> MusicMatcher.best(command.query, songs)?.let { "song ${it.title} on ${command.on}" }
        is Command.Navigate -> "to " + TextNormalizer.fold(command.destination).replace(THOUSAND, "mil")
        is Command.Call -> "call " + TextNormalizer.fold(command.contact)
        else -> command.toString()
    }

    private val THOUSAND = Regex("""\b1 ?000\b""")
}
