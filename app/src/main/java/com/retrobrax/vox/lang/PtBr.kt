// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.lang

import com.retrobrax.vox.nlu.Command
import com.retrobrax.vox.nlu.MusicApp
import com.retrobrax.vox.nlu.NumberWords
import com.retrobrax.vox.nlu.RuleSet
import com.retrobrax.vox.nlu.SavedPlace
import com.retrobrax.vox.nlu.pattern
import com.retrobrax.vox.nlu.phrases
import java.util.Locale

/** Brazilian Portuguese. Patterns are folded text: no accents ("musica", "ate"). */
internal object PtBr : LanguagePack {
    override val id = "pt-BR"
    override val locale: Locale = Locale.forLanguageTag(id)
    override val displayName = "Português (Brasil)"

    // The pt model has no "hey". "oi vox" first: it is the one the settings screen
    // shows. Through the grammar recognizer the short "ei" is mostly swallowed
    // ("vox" alone comes out), so "ei vox" triggered 4 times in 15 and "oi vox" /
    // "ok vox" 15 in 15 (synthetic voice, 2026-12-02, docs/operations/TESTING.md
    // "Listening bench"). "ei" / "hei" stay for whoever says them.
    override val wakePhrases = listOf("oi vox", "ok vox", "ei vox", "hei vox")

    override val numbers = NumberWords(
        values = mapOf(
            "zero" to 0, "um" to 1, "uma" to 1, "dois" to 2, "duas" to 2, "tres" to 3, "quatro" to 4,
            "cinco" to 5, "seis" to 6, "sete" to 7, "oito" to 8, "nove" to 9, "dez" to 10,
            "onze" to 11, "doze" to 12, "treze" to 13, "catorze" to 14, "quatorze" to 14,
            "quinze" to 15, "dezesseis" to 16, "dezessete" to 17, "dezoito" to 18, "dezenove" to 19,
            "vinte" to 20, "trinta" to 30, "quarenta" to 40, "cinquenta" to 50, "sessenta" to 60,
            "setenta" to 70, "oitenta" to 80, "noventa" to 90,
        ),
        hundred = setOf("cem", "cento"),
        connectors = setOf("e"),
        suffixes = listOf("por cento", "porcento"),
        maximum = setOf("maximo", "max", "tudo", "total"),
        minimum = setOf("minimo", "min"),
        points = setOf("ponto", "pontos", "virgula"),
    )

    private const val ARTICLE = "(?: (?:o|a|os|as))?"
    private const val NAV_VERB =
        "(?:me )?(?:leva|leve|levar|vamos|vai|va|ir|navega|navegar|navegue|rota|tracar rota|traca rota|trace rota|" +
            "me guia|guia|dirige|dirigir|volta|voltar)(?: me)?"
    private const val NAV_PREP = "(?: (?:pra|para|pro|ao|aos|a|as|ate|no|na|nos|nas|em))"

    // The small pt model has no "spotify": these are what it writes instead.
    private const val SPOTIFY = "(?:spotify|suporte|esporte|esportes|pote)(?: fe)?"

    private const val PLAY_ANYTHING =
        "(?:continua|continuar|continue|retoma|retomar|retome|despausa|play|toca|tocar|toque|solta|solte)" +
            "(?: (?:a|o|uma|um|alguma))?(?: (?:musica|musicas|som|coisa))?"

    // How the model mishears the verbs, measured with the listening bench: "abre o" comes
    // out as "abril", "abreu", "abriu", "abri"; "abaixa" as "abaixo"; "aumenta o" as
    // "aumento do"; "passa" as "passe"; "volta" as "volto". Nobody says these to a car
    // in the past tense, so they read as the command.
    // "liga o rádio", "sintoniza a rádio", "coloca na rádio"; "ligo"/"ligou" as the model writes "liga o".
    private const val RADIO_START =
        "(?:(?:liga|ligar|ligue|ligo|ligou|coloca|coloque|poe|bota|sintoniza|sintonizar|sintonize|muda|mude|toca|toque|" +
            "abre|abrir|abra|abril|abreu|abriu|abri)(?: (?:o|a|na|no|em|pra|para))? )?(?:(?:o|a) )?"

    private fun radio(frequency: String) = numbers.tenths(frequency)?.takeIf { it in Command.Radio.FM }?.let { Command.Radio(it) }

    private const val OPEN_VERB =
        "(?:abre|abrir|abra|abril|abreu|abriu|abri|inicia|iniciar|inicie|executa|executar|mostra|mostrar|mostre|" +
            "entra|entrar|entre)"

    override val rules = RuleSet(
        fillerPrefixes = listOf(
            "por favor", "por gentileza", "voce pode", "voce poderia", "voce consegue", "pode", "poderia",
            "consegue", "da pra", "oi vox", "ei vox", "hei vox", "ok vox", "vox",
        ),
        fillerSuffixes = listOf("por favor", "por gentileza", "obrigado", "obrigada", "agora"),
        rules = listOf(
            phrases(Command.Cancel, "cancela", "cancelar", "cancele", "esquece", "esqueca", "deixa pra la", "nada", "nao", "para de ouvir"),
            phrases(Command.Mute, "mudo", "modo mudo", "silencio", "muta", "mutar", "sem som", "tira o som", "desliga o som"),
            phrases(
                Command.VolumeUp,
                "(?:aumenta|aumentar|aumente|aumento|sobe|subir|suba)(?: (?:o|do|no))? (?:volume|som)(?: um pouco)?",
                "(?:volume )?mais alto",
            ),
            phrases(
                Command.VolumeDown,
                "(?:abaixa|abaixar|abaixe|abaixo|a baixo|baixa|baixar|baixe|diminui|diminuir|diminua|reduz|reduzir|reduza)" +
                    "(?: (?:o|do|no))? (?:volume|som)(?: um pouco)?",
                "(?:volume )?mais baixo",
            ),
            pattern(
                "(?:(?:coloca|coloque|poe|bota|deixa|deixe|ajusta|ajuste|muda|mude)(?: o)? )?volume" +
                    "(?: (?:no|na|para|pra|pro|em|a))? (?<level>.+)",
            ) { s -> numbers.level(s.folded("level"))?.let(Command::VolumeSet) },
            phrases(Command.Pause, "(?:pausa|pausar|pause|para|pare|parar)(?: (?:a musica|o som|a reproducao))?"),
            phrases(
                Command.Next,
                "(?:proxima|proximo)(?: a)?(?: (?:musica|faixa|cancao))?",
                "(?:pula|pular|pule|passa|passar|passe|avanca|avancar)(?: (?:a|essa|esta|uma))?(?: (?:musica|faixa))?",
                "skip", "next",
            ),
            phrases(
                Command.Previous,
                "(?:musica|faixa) anterior", "anterior",
                "(?:volta|voltar|volto)(?: (?:a|uma))?(?: (?:musica|faixa))?",
            ),
            // Radio before "toca …" and "liga …": "liga o rádio" is not a call.
            pattern("$RADIO_START(?:radio|fm)(?: fm)?(?: (?:na|no|em|a))? (?<freq>.+)") { s -> radio(s.folded("freq")) },
            phrases(Command.Radio(null), "$RADIO_START(?:radio|fm)"),
            // A frequency alone: the model often drops "rádio" ("oitenta e nove ponto um").
            pattern("(?<freq>.+ (?:ponto|pontos|virgula) .+)") { s -> radio(s.folded("freq")) },
            phrases(Command.Play, PLAY_ANYTHING),
            phrases(Command.PlaySearch("", MusicApp.SPOTIFY), "$PLAY_ANYTHING (?:no|pelo) $SPOTIFY"),
            pattern(
                "(?:toca|tocar|toque|coloca|coloque|bota|bote|poe|ponha|quero ouvir|ouvir|solta|solte)" +
                    "(?: (?:a|o|as|os|um|uma|uns|umas|de|do|da|musica|musicas))* (?<query>.+?)(?<spotify> (?:no|pelo) $SPOTIFY)?",
            ) { s -> Command.PlaySearch(s.text("query"), MusicApp.SPOTIFY.takeIf { s.folded("spotify").isNotEmpty() }) },
            // "pra casa" alone too: the model often drops the verb ("me leva pro trabalho" → "para o trabalho").
            pattern(
                "(?:$NAV_VERB$NAV_PREP?|pra|para|pro)(?: (?:o|a|minha|meu))* (?<place>casa|trabalho|servico|escritorio|firma|empresa)",
            ) { s ->
                Command.NavigateSaved(if (s.folded("place") == "casa") SavedPlace.HOME else SavedPlace.WORK)
            },
            pattern("$NAV_VERB$NAV_PREP$ARTICLE (?<dest>.+)") { s -> Command.Navigate(s.text("dest")) },
            pattern(
                "(?:liga|ligar|ligue|chama|chamar|chame|telefona|telefonar|telefone|disca|discar|faz uma ligacao)" +
                    "(?: (?:para|pra|pro|pros|a|ao|o|com))* (?<contact>.+)",
            ) { s -> Command.Call(s.text("contact")) },
            pattern(
                "$OPEN_VERB(?: (?:o|a|os|as|no|na|em))?(?: (?:aplicativo|app|programa))?(?: (?:do|da|de|o|a))? (?<app>.+)",
            ) { s -> Command.OpenApp(s.text("app")) },
        ),
    )

    override val appAliases = mapOf(
        "configuracoes" to "settings",
        "configuracao" to "settings",
        "ajustes" to "settings",
        "mapas" to "maps",
        "mapa" to "maps",
        "musica" to "music",
        // The QF unit's camera apps (docs/FINDINGS.md): "AUX" is the reverse-camera app's entry;
        // a bare "câmera" finds "Front Camera" by word.
        "camera de re" to "aux",
        "camera traseira" to "aux",
        "camera frontal" to "front camera",
        "camera da frente" to "front camera",
        "camera dianteira" to "front camera",
        "camera 360" to "360 panorama",
        "camera trezentos e sessenta" to "360 panorama",
        "trezentos e sessenta" to "360 panorama",
        "telefone" to "phone",
        "navegador" to "browser",
        // App names the small pt model has no word for, as it writes them (listening bench).
        "quase" to "waze",
        "base" to "waze",
        "asia" to "waze",
        "suporte" to "spotify",
        "suporte fe" to "spotify",
        "esporte" to "spotify",
        "esportes" to "spotify",
        "esporte fe" to "spotify",
        "pote" to "spotify",
        "dizer" to "deezer",
        "dizem" to "deezer",
    )

    override val phrases = object : Phrases {
        override fun didNotUnderstand() = "Não entendi."
        override fun error() = "Algo deu errado."
        override fun cancelled() = "Tudo bem."
        override fun callsNotReady() = "Ainda não sei fazer ligações."
        override fun noSavedPlace(place: SavedPlace) = when (place) {
            SavedPlace.HOME -> "Você ainda não salvou o endereço de casa."
            SavedPlace.WORK -> "Você ainda não salvou o endereço do trabalho."
        }
        override fun noNavApp() = "Não encontrei o Waze nem o Google Maps."
        override fun navigatingTo(destination: String) = "Indo para $destination."
        override fun navigatingToSaved(place: SavedPlace) = when (place) {
            SavedPlace.HOME -> "Indo para casa."
            SavedPlace.WORK -> "Indo para o trabalho."
        }
        override fun playing(query: String) = "Tocando $query."
        override fun noMusicApp() = "Não encontrei um aplicativo de música."
        override fun notInLibrary(query: String) = "Não encontrei $query nas músicas da central."
        override fun musicAppUnavailable(name: String) = "O $name não está instalado ou está desativado."
        override fun volume(percent: Int) = "Volume em $percent por cento."
        override fun appNotFound(name: String) = "Não encontrei o aplicativo $name."
        override fun opening(name: String) = "Abrindo $name."
        override fun needsBackgroundPermission() =
            "Preciso de permissão para abrir aplicativos em segundo plano. Abra o Retrobrax Vox para ativar."
        override fun noRadioApp() = "Não encontrei o aplicativo de rádio."
        override fun radioCannotTune(tenthsMhz: Int) =
            "Abrindo o rádio. Ainda não sei sintonizar ${tenthsMhz / 10},${tenthsMhz % 10} nesta central."
        override fun tuningRadio(tenthsMhz: Int) = "Sintonizando ${tenthsMhz / 10},${tenthsMhz % 10}."
        override fun volumeUnchanged() = "Não consegui mudar o volume desta central."
    }
}
