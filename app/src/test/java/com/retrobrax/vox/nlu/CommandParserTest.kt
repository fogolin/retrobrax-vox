// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

import org.junit.Assert.assertEquals
import org.junit.Test

class CommandParserTest {
    private val parser = CommandParser()
    private fun p(s: String) = parser.parse(s)

    @Test fun navigation_pt() {
        assertEquals(Command.Navigate("aeroporto de congonhas"), p("Me leva para o Aeroporto de Congonhas"))
        assertEquals(Command.Navigate("posto shell"), p("navegar até o posto shell"))
        assertEquals(Command.Navigate("shopping"), p("vamos ao shopping"))
        assertEquals(Command.NavigateSaved(SavedPlace.HOME), p("me leva pra casa"))
        assertEquals(Command.NavigateSaved(SavedPlace.WORK), p("rota para o trabalho"))
    }

    @Test fun navigation_en() {
        assertEquals(Command.Navigate("airport"), p("navigate to the airport"))
        assertEquals(Command.NavigateSaved(SavedPlace.HOME), p("take me home"))
        assertEquals(Command.NavigateSaved(SavedPlace.WORK), p("go to work please"))
    }

    @Test fun media() {
        assertEquals(Command.Pause, p("pausa"))
        assertEquals(Command.Play, p("continua"))
        assertEquals(Command.Play, p("toca música"))
        assertEquals(Command.Next, p("próxima música"))
        assertEquals(Command.Previous, p("música anterior"))
        assertEquals(Command.Next, p("skip"))
        // Slots keep accents, so the reply reads "Tocando legião urbana".
        assertEquals(Command.PlaySearch("legião urbana"), p("toca Legião Urbana"))
        assertEquals(Command.PlaySearch("jazz"), p("play some jazz"))
    }

    @Test fun volume() {
        assertEquals(Command.VolumeUp, p("aumenta o volume"))
        assertEquals(Command.VolumeDown, p("abaixa o som"))
        assertEquals(Command.VolumeDown, p("turn it down"))
        assertEquals(Command.Mute, p("mudo"))
        assertEquals(Command.VolumeSet(50), p("volume cinquenta"))
        assertEquals(Command.VolumeSet(25), p("coloca o volume em vinte e cinco"))
        assertEquals(Command.VolumeSet(30), p("set volume to thirty"))
        assertEquals(Command.VolumeSet(100), p("volume no máximo"))
    }

    @Test fun calls_and_apps() {
        assertEquals(Command.Call("mãe"), p("liga pra mãe"))
        assertEquals(Command.Call("john"), p("call John"))
        assertEquals(Command.OpenApp("waze"), p("abre o Waze"))
        assertEquals(Command.OpenApp("spotify"), p("abre o aplicativo do spotify"))
        assertEquals(Command.OpenApp("camera 360"), p("open camera 360"))
    }

    @Test fun politeness_and_cancel() {
        assertEquals(Command.Pause, p("por favor pausa"))
        assertEquals(Command.NavigateSaved(SavedPlace.HOME), p("você pode me levar pra casa por favor"))
        assertEquals(Command.Cancel, p("cancela"))
        assertEquals(Command.Cancel, p("never mind"))
    }

    @Test fun unknown() {
        assertEquals(Command.Unknown("qual a previsão do tempo"), p("qual a previsão do tempo"))
        assertEquals(Command.Unknown(""), p(""))
        assertEquals(Command.Unknown(""), p("  ?! "))
        assertEquals(Command.Unknown("vamos embora"), p("vamos embora"))
    }

    @Test fun wake_phrase_said_with_the_command() {
        assertEquals(Command.Pause, p("ei vox pausa"))
        assertEquals(Command.Next, p("hey vox next song please"))
    }

    @Test fun more_portuguese() {
        assertEquals(Command.NavigateSaved(SavedPlace.HOME), p("volta pra casa"))
        assertEquals(Command.NavigateSaved(SavedPlace.WORK), p("me leva pro escritório"))
        assertEquals(Command.Navigate("são paulo"), p("me leva para São Paulo"))
        assertEquals(Command.PlaySearch("jazz"), p("coloca um jazz"))
        assertEquals(Command.PlaySearch("legião urbana"), p("toca legião urbana no spotify"))
        assertEquals(Command.Previous, p("volta a música"))
        assertEquals(Command.VolumeSet(0), p("volume no mínimo"))
        assertEquals(Command.VolumeSet(100), p("volume cento e vinte"))
        assertEquals(Command.VolumeSet(40), p("volume 40"))
        assertEquals(Command.OpenApp("câmera"), p("abre a câmera"))
        // An unparseable level is not a volume command.
        assertEquals(Command.Unknown("volume talvez"), p("volume talvez"))
    }

    @Test fun more_english() {
        assertEquals(Command.VolumeSet(100), p("volume max"))
        assertEquals(Command.VolumeSet(100), p("set the volume to one hundred"))
        assertEquals(Command.VolumeSet(45), p("volume forty-five percent"))
        assertEquals(Command.VolumeUp, p("turn up the music"))
        assertEquals(Command.Previous, p("previous track"))
        assertEquals(Command.Play, p("resume"))
        assertEquals(Command.PlaySearch("metallica"), p("play Metallica on Spotify"))
        assertEquals(Command.OpenApp("spotify"), p("open the Spotify app"))
    }

    @Test fun one_language_at_run_time() {
        val pt = CommandParser(listOf(com.retrobrax.vox.lang.Languages.PT_BR))
        val en = CommandParser(listOf(com.retrobrax.vox.lang.Languages.EN_US))
        assertEquals(Command.Unknown("take me home"), pt.parse("take me home"))
        assertEquals(Command.Unknown("me leva pra casa"), en.parse("me leva pra casa"))
        assertEquals(Command.NavigateSaved(SavedPlace.HOME), en.parse("take me home"))
    }
}
