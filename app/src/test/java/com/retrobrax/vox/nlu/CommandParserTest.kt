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
        assertEquals(Command.PlaySearch("legião urbana", MusicApp.SPOTIFY), p("toca legião urbana no spotify"))
        assertEquals(Command.PlaySearch("", MusicApp.SPOTIFY), p("toca música no spotify"))
        assertEquals(Command.PlaySearch("garota nacional"), p("toca a música garota nacional")) // no app named: the library
        assertEquals(Command.Previous, p("volta a música"))
        assertEquals(Command.VolumeSet(0), p("volume no mínimo"))
        assertEquals(Command.VolumeSet(100), p("volume cento e vinte"))
        assertEquals(Command.VolumeSet(40), p("volume 40"))
        assertEquals(Command.OpenApp("câmera"), p("abre a câmera"))
        assertEquals(Command.OpenApp("câmera de ré"), p("abre a câmera de ré"))
        assertEquals(Command.OpenApp("câmera trezentos e sessenta"), p("abre a câmera trezentos e sessenta"))
        // An unparseable level is not a volume command.
        assertEquals(Command.Unknown("volume talvez"), p("volume talvez"))
    }

    /**
     * Transcripts vosk-model-small-pt-0.3 gave for spoken commands (listening bench,
     * synthetic pt-BR voice, 2026-12-02), next to what was said.
     */
    @Test fun as_the_small_pt_model_hears_them() {
        assertEquals(Command.OpenApp("google maps"), p("abril google maps")) // abre o google maps
        assertEquals(Command.OpenApp("google maps"), p("abriu o google maps"))
        assertEquals(Command.OpenApp("youtube"), p("abreu youtube")) // abre o youtube
        assertEquals(Command.OpenApp("configurações"), p("abri as configurações"))
        assertEquals(Command.OpenApp("quase"), p("abril quase")) // abre o waze: AppMatcher's alias does the rest
        assertEquals(Command.OpenApp("suporte"), p("abre o suporte")) // abre o spotify
        assertEquals(Command.OpenApp("dizer"), p("abreu dizer")) // abre o deezer
        assertEquals(Command.PlaySearch("", MusicApp.SPOTIFY), p("toca no suporte")) // toca no spotify
        assertEquals(Command.PlaySearch("legião urbana", MusicApp.SPOTIFY), p("toca legião urbana no suporte"))
        assertEquals(Command.PlaySearch("legião urbana", MusicApp.SPOTIFY), p("toca a legião urbana no esporte"))
        assertEquals(Command.Next, p("passe uma música")) // próxima música
        assertEquals(Command.Next, p("próxima a música"))
        assertEquals(Command.Previous, p("volto a música")) // volta a música
        assertEquals(Command.VolumeUp, p("aumento do volume")) // aumenta o volume
        assertEquals(Command.VolumeDown, p("abaixo o volume")) // abaixa o volume
        assertEquals(Command.VolumeDown, p("a baixo volume"))
        assertEquals(Command.NavigateSaved(SavedPlace.WORK), p("para o trabalho")) // me leva pro trabalho
        assertEquals(Command.NavigateSaved(SavedPlace.HOME), p("para casa")) // leva para casa
        assertEquals(Command.Pause, p("oi vox pausa"))
        // Still nothing on their own.
        assertEquals(Command.Unknown("abril"), p("abril"))
        assertEquals(Command.Pause, p("para"))
    }

    @Test fun radio() {
        assertEquals(Command.Radio(891), p("rádio 89.1"))
        assertEquals(Command.Radio(891), p("rádio oitenta e nove ponto um"))
        assertEquals(Command.Radio(940), p("sintoniza rádio noventa e quatro vírgula zero")) // as the model wrote it
        assertEquals(Command.Radio(1011), p("coloca na rádio cento e um ponto um"))
        assertEquals(Command.Radio(891), p("oitenta e nove ponto um")) // "rádio" dropped
        assertEquals(Command.Radio(null), p("liga o rádio")) // not a call
        assertEquals(Command.Radio(null), p("ligo rádio"))
        assertEquals(Command.Radio(null), p("abre o rádio"))
        assertEquals(Command.Radio(null), p("rádio"))
        assertEquals(Command.Radio(1015), p("tune to one hundred one point five"))
        assertEquals(Command.Radio(891), p("radio 89.1"))
        assertEquals(Command.Radio(null), p("turn on the radio"))
        assertEquals(Command.Radio(null), p("play the radio"))
        // Outside the FM band, or no decimal: not a station.
        assertEquals(Command.Unknown("rádio 120.5"), p("rádio 120.5"))
        assertEquals(Command.Unknown("oitenta e nove pontos"), p("oitenta e nove pontos"))
        assertEquals(Command.Call("maria"), p("liga para a Maria"))
    }

    @Test fun more_english() {
        assertEquals(Command.VolumeSet(100), p("volume max"))
        assertEquals(Command.VolumeSet(100), p("set the volume to one hundred"))
        assertEquals(Command.VolumeSet(45), p("volume forty-five percent"))
        assertEquals(Command.VolumeUp, p("turn up the music"))
        assertEquals(Command.Previous, p("previous track"))
        assertEquals(Command.Play, p("resume"))
        assertEquals(Command.PlaySearch("metallica", MusicApp.SPOTIFY), p("play Metallica on Spotify"))
        assertEquals(Command.PlaySearch("metallica"), p("play Metallica"))
        assertEquals(Command.PlaySearch("", MusicApp.SPOTIFY), p("play music on Spotify"))
        assertEquals(Command.OpenApp("spotify"), p("open the Spotify app"))
    }

    /** Spanish on its own parser: with every language, Portuguese rules would catch some phrases first. */
    private val es = CommandParser(listOf(com.retrobrax.vox.lang.Languages.ES_419))
    private fun e(s: String) = es.parse(s)

    @Test fun navigation_es() {
        assertEquals(Command.Navigate("aeropuerto"), e("Llévame al aeropuerto"))
        assertEquals(Command.Navigate("farmacia más cercana"), e("navega hasta la farmacia más cercana"))
        assertEquals(Command.Navigate("ciudad de méxico"), e("quiero ir a Ciudad de México"))
        assertEquals(Command.NavigateSaved(SavedPlace.HOME), e("llévame a casa"))
        assertEquals(Command.NavigateSaved(SavedPlace.HOME), e("me puedes llevar a mi casa por favor"))
        assertEquals(Command.NavigateSaved(SavedPlace.WORK), e("vamos al trabajo"))
        assertEquals(Command.NavigateSaved(SavedPlace.WORK), e("regresa a la oficina"))
    }

    @Test fun media_es() {
        assertEquals(Command.Pause, e("pausa"))
        assertEquals(Command.Pause, e("detén la música"))
        assertEquals(Command.Play, e("continúa"))
        assertEquals(Command.Play, e("pon música"))
        assertEquals(Command.Play, e("dale play"))
        assertEquals(Command.Next, e("siguiente canción"))
        assertEquals(Command.Next, e("pasa a la siguiente"))
        assertEquals(Command.Next, e("salta esta canción"))
        assertEquals(Command.Previous, e("canción anterior"))
        assertEquals(Command.Previous, e("pon la anterior"))
        assertEquals(Command.Previous, e("regresa la canción"))
        assertEquals(Command.Previous, e("atrás"))
        assertEquals(Command.PlaySearch("maná"), e("pon a Maná"))
        assertEquals(Command.PlaySearch("jazz"), e("pon algo de jazz"))
        assertEquals(Command.PlaySearch("soda stereo", MusicApp.SPOTIFY), e("quiero escuchar Soda Stereo en Spotify"))
        assertEquals(Command.PlaySearch("", MusicApp.SPOTIFY), e("pon música en Spotify"))
        assertEquals(Command.PlaySearch("juanes"), e("reproduce canciones de Juanes"))
    }

    @Test fun radio_es() {
        assertEquals(Command.Radio(891), e("radio 89.1"))
        assertEquals(Command.Radio(891), e("pon la radio en ochenta y nueve punto uno"))
        assertEquals(Command.Radio(1015), e("sintoniza la radio ciento uno coma cinco"))
        assertEquals(Command.Radio(947), e("noventa y cuatro punto siete"))
        assertEquals(Command.Radio(null), e("prende la radio"))
        assertEquals(Command.Radio(null), e("pon la radio")) // not a song
        assertEquals(Command.Unknown("radio 120.5"), e("radio 120.5"))
        assertEquals(Command.PlaySearch("radiohead"), e("pon a Radiohead"))
    }

    @Test fun volume_es() {
        assertEquals(Command.VolumeUp, e("sube el volumen"))
        assertEquals(Command.VolumeUp, e("súbele"))
        assertEquals(Command.VolumeUp, e("más fuerte"))
        assertEquals(Command.VolumeDown, e("baja el volumen un poco"))
        assertEquals(Command.VolumeDown, e("bájale"))
        assertEquals(Command.VolumeDown, e("más bajo"))
        assertEquals(Command.Mute, e("silencio"))
        assertEquals(Command.Mute, e("quita el sonido"))
        assertEquals(Command.VolumeSet(50), e("volumen al cincuenta"))
        assertEquals(Command.VolumeSet(25), e("pon el volumen en veinticinco"))
        assertEquals(Command.VolumeSet(35), e("volumen treinta y cinco por ciento"))
        assertEquals(Command.VolumeSet(100), e("sube el volumen al máximo"))
        assertEquals(Command.VolumeSet(0), e("volumen al mínimo"))
        assertEquals(Command.Unknown("volumen quizás"), e("volumen quizás"))
    }

    @Test fun calls_apps_and_cancel_es() {
        assertEquals(Command.Call("mamá"), e("llama a mamá"))
        assertEquals(Command.Call("juan"), e("llámale a Juan"))
        assertEquals(Command.OpenApp("waze"), e("abre Waze"))
        assertEquals(Command.OpenApp("spotify"), e("abre la aplicación de Spotify"))
        assertEquals(Command.OpenApp("cámara"), e("abre la cámara"))
        assertEquals(Command.Cancel, e("cancela"))
        assertEquals(Command.Cancel, e("olvídalo"))
        assertEquals(Command.Pause, e("oye vox pausa"))
        assertEquals(Command.Next, e("hey vox siguiente por favor"))
        assertEquals(Command.Unknown("qué hora es"), e("qué hora es"))
    }

    @Test fun one_language_at_run_time() {
        val pt = CommandParser(listOf(com.retrobrax.vox.lang.Languages.PT_BR))
        val en = CommandParser(listOf(com.retrobrax.vox.lang.Languages.EN_US))
        assertEquals(Command.Unknown("take me home"), pt.parse("take me home"))
        assertEquals(Command.Unknown("me leva pra casa"), en.parse("me leva pra casa"))
        assertEquals(Command.NavigateSaved(SavedPlace.HOME), en.parse("take me home"))
        assertEquals(Command.Unknown("take me home"), es.parse("take me home"))
    }
}
