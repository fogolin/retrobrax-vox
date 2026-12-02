// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.lang

import com.retrobrax.vox.nlu.Command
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

    // The pt model has no "hey"; "ei" / "hei" is how it hears it.
    override val wakePhrases = listOf("ei vox", "hei vox", "ok vox")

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
    )

    private const val ARTICLE = "(?: (?:o|a|os|as))?"
    private const val NAV_VERB =
        "(?:me )?(?:leva|leve|levar|vamos|vai|va|ir|navega|navegar|navegue|rota|tracar rota|traca rota|trace rota|" +
            "me guia|guia|dirige|dirigir|volta|voltar)(?: me)?"
    private const val NAV_PREP = "(?: (?:pra|para|pro|ao|aos|a|as|ate|no|na|nos|nas|em))"

    override val rules = RuleSet(
        fillerPrefixes = listOf(
            "por favor", "por gentileza", "voce pode", "voce poderia", "voce consegue", "pode", "poderia",
            "consegue", "da pra", "ei vox", "hei vox", "ok vox", "vox",
        ),
        fillerSuffixes = listOf("por favor", "por gentileza", "obrigado", "obrigada", "agora"),
        rules = listOf(
            phrases(Command.Cancel, "cancela", "cancelar", "cancele", "esquece", "esqueca", "deixa pra la", "nada", "nao", "para de ouvir"),
            phrases(Command.Mute, "mudo", "modo mudo", "silencio", "muta", "mutar", "sem som", "tira o som", "desliga o som"),
            phrases(
                Command.VolumeUp,
                "(?:aumenta|aumentar|aumente|sobe|subir|suba)(?: o)? (?:volume|som)(?: um pouco)?",
                "(?:volume )?mais alto",
            ),
            phrases(
                Command.VolumeDown,
                "(?:abaixa|abaixar|abaixe|baixa|baixar|baixe|diminui|diminuir|diminua|reduz|reduzir|reduza)(?: o)? (?:volume|som)(?: um pouco)?",
                "(?:volume )?mais baixo",
            ),
            pattern(
                "(?:(?:coloca|coloque|poe|bota|deixa|deixe|ajusta|ajuste|muda|mude)(?: o)? )?volume" +
                    "(?: (?:no|na|para|pra|pro|em|a))? (?<level>.+)",
            ) { s -> numbers.level(s.folded("level"))?.let(Command::VolumeSet) },
            phrases(Command.Pause, "(?:pausa|pausar|pause|para|pare|parar)(?: (?:a musica|o som|a reproducao))?"),
            phrases(
                Command.Next,
                "(?:proxima|proximo)(?: (?:musica|faixa|cancao))?",
                "(?:pula|pular|pule|passa|passar|avanca|avancar)(?: (?:a|essa|esta))?(?: (?:musica|faixa))?",
                "skip", "next",
            ),
            phrases(
                Command.Previous,
                "(?:musica|faixa) anterior", "anterior",
                "(?:volta|voltar)(?: (?:a|uma))?(?: (?:musica|faixa))?",
            ),
            phrases(
                Command.Play,
                "(?:continua|continuar|continue|retoma|retomar|retome|despausa|play|toca|tocar|toque|solta|solte)" +
                    "(?: (?:a|o|uma|um|alguma))?(?: (?:musica|musicas|som|coisa))?",
            ),
            pattern(
                "(?:toca|tocar|toque|coloca|coloque|bota|bote|poe|ponha|quero ouvir|ouvir|solta|solte)" +
                    "(?: (?:a|o|as|os|um|uma|uns|umas|de|do|da|musica|musicas))* (?<query>.+?)(?: (?:no|pelo) spotify)?",
            ) { s -> Command.PlaySearch(s.text("query")) },
            pattern("$NAV_VERB$NAV_PREP?(?: (?:o|a|minha|meu))* (?<place>casa|trabalho|servico|escritorio|firma|empresa)") { s ->
                Command.NavigateSaved(if (s.folded("place") == "casa") SavedPlace.HOME else SavedPlace.WORK)
            },
            pattern("$NAV_VERB$NAV_PREP$ARTICLE (?<dest>.+)") { s -> Command.Navigate(s.text("dest")) },
            pattern(
                "(?:liga|ligar|ligue|chama|chamar|chame|telefona|telefonar|telefone|disca|discar|faz uma ligacao)" +
                    "(?: (?:para|pra|pro|pros|a|ao|o|com))* (?<contact>.+)",
            ) { s -> Command.Call(s.text("contact")) },
            pattern(
                "(?:abre|abrir|abra|inicia|iniciar|inicie|executa|executar|mostra|mostrar|mostre|entra|entrar|entre)" +
                    "(?: (?:o|a|no|na|em))?(?: (?:aplicativo|app|programa))?(?: (?:do|da|de|o|a))? (?<app>.+)",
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
        "camera de re" to "camera",
        "telefone" to "phone",
        "navegador" to "browser",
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
        override fun volume(percent: Int) = "Volume em $percent por cento."
        override fun appNotFound(name: String) = "Não encontrei o aplicativo $name."
        override fun opening(name: String) = "Abrindo $name."
        override fun needsBackgroundPermission() =
            "Preciso de permissão para abrir aplicativos em segundo plano. Abra o Retrobrax Vox para ativar."
    }
}
