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

/**
 * Latin American Spanish. Patterns are folded text: no accents and "ñ" as "n"
 * ("llevame", "cancion", "manana"). Replies use "tú" and wording common across
 * the region.
 */
internal object Es419 : LanguagePack {
    override val id = "es-419"
    override val locale: Locale = Locale.forLanguageTag(id)
    override val displayName = "Español (Latinoamérica)"

    override val wakePhrases = listOf("oye vox", "hey vox", "ok vox")

    override val numbers = NumberWords(
        values = mapOf(
            "cero" to 0, "un" to 1, "uno" to 1, "una" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4,
            "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10,
            "once" to 11, "doce" to 12, "trece" to 13, "catorce" to 14, "quince" to 15,
            "dieciseis" to 16, "diecisiete" to 17, "dieciocho" to 18, "diecinueve" to 19, "veinte" to 20,
            // 21–29 are one word.
            "veintiun" to 21, "veintiuno" to 21, "veintiuna" to 21, "veintidos" to 22, "veintitres" to 23,
            "veinticuatro" to 24, "veinticinco" to 25, "veintiseis" to 26, "veintisiete" to 27,
            "veintiocho" to 28, "veintinueve" to 29,
            "treinta" to 30, "cuarenta" to 40, "cincuenta" to 50, "sesenta" to 60, "setenta" to 70,
            "ochenta" to 80, "noventa" to 90,
        ),
        hundred = setOf("cien", "ciento"),
        connectors = setOf("y"),
        suffixes = listOf("por ciento", "porciento"),
        maximum = setOf("maximo", "max", "todo", "tope"),
        minimum = setOf("minimo", "min"),
        points = setOf("punto", "puntos", "coma"),
    )

    private const val ARTICLE = "(?: (?:el|la|los|las))?"
    private const val NAV_VERB =
        "(?:me )?(?:llevame|lleveme|llevarme|llevar|llevas|lleva|vamos|ve|ir|irme|quiero ir|navega|navegar|navegue|" +
            "ruta|traza(?: una)? ruta|trazar(?: una)? ruta|guiame|guia|maneja|manejar|conduce|conducir|" +
            "vuelve|volver|regresa|regresar|regresame)"
    private const val NAV_PREP = "(?: (?:a|al|hacia|hasta|para|pa|en))"
    private const val SONG = "(?:cancion|tema|pista)"
    private const val PLAY_ANYTHING =
        "(?:continua|continuar|continue|reanuda|reanudar|reanude|sigue|seguir|play|dale play|reproduce|reproducir|" +
            "pon|poner|toca|tocar|quita la pausa)(?: (?:la|el|una|un|algo de))?(?: (?:musica|cancion|sonido))?"

    // "prende la radio", "pon la radio en noventa y cuatro punto uno".
    private const val RADIO_START =
        "(?:(?:prende|prender|prenda|enciende|encender|encienda|pon|ponme|poner|ponga|abre|abrir|abra|sintoniza|sintonizar|" +
            "cambia|cambiar|toca|tocar)(?: (?:a|al|en))? )?(?:(?:la|el) )?"

    private fun radio(frequency: String) = numbers.tenths(frequency)?.takeIf { it in Command.Radio.FM }?.let { Command.Radio(it) }

    override val rules = RuleSet(
        fillerPrefixes = listOf(
            "por favor", "me puedes", "me podrias", "me puede", "me podria", "puedes", "podrias", "puede", "podria",
            "oye vox", "hey vox", "ok vox", "vox", "oye",
        ),
        fillerSuffixes = listOf("por favor", "gracias", "ahora", "ya"),
        rules = listOf(
            phrases(
                Command.Cancel,
                "cancela", "cancelar", "cancele", "olvidalo", "olvidate", "olvida", "dejalo", "deja asi", "nada", "no",
                "ya no", "deja de escuchar",
            ),
            phrases(
                Command.Mute,
                "mudo", "silencio", "modo silencio", "silencia(?:r)?(?: (?:el|la) (?:sonido|musica|volumen))?",
                "sin sonido", "(?:quita|quitar|apaga|apagar) el sonido", "mutea", "mutear",
            ),
            phrases(
                Command.VolumeUp,
                "(?:sube|subir|suba|subele|aumenta|aumentar|aumente|aumentale)(?: (?:el|al))? (?:volumen|sonido)(?: un poco)?",
                "subele(?: un poco)?", "(?:volumen )?mas (?:alto|fuerte)",
            ),
            phrases(
                Command.VolumeDown,
                "(?:baja|bajar|baje|bajale|disminuye|disminuir|disminuya|reduce|reducir|reduzca)(?: (?:el|al))?" +
                    " (?:volumen|sonido)(?: un poco)?",
                "bajale(?: un poco)?", "(?:volumen )?mas (?:bajo|suave)",
            ),
            pattern(
                "(?:(?:pon|ponga|poner|pone|deja|deje|ajusta|ajuste|cambia|cambie|sube|subir|baja|bajar)(?: el)? )?volumen" +
                    "(?: (?:al|a|en|en el))? (?<level>.+)",
            ) { s -> numbers.level(s.folded("level"))?.let(Command::VolumeSet) },
            phrases(
                Command.Pause,
                "(?:pausa|pausar|pause|deten|detener|detenga|para|parar|pare)" +
                    "(?: (?:la musica|la cancion|el sonido|la reproduccion))?",
            ),
            phrases(
                Command.Next,
                "(?:(?:pasa|pasar|pase|salta|saltar|salte|pon|ve)(?: a)? )?(?:(?:la|el) )?(?:siguiente|proxima|proximo)(?: $SONG)?",
                "$SONG siguiente",
                "(?:salta|saltar|salte|pasa|pasar|pase|cambia|cambiar)(?: (?:la|esta|esa|el|este|ese))?(?: $SONG)?",
                "skip", "next",
            ),
            phrases(
                Command.Previous,
                "(?:(?:vuelve|volver|regresa|regresar|pon|ve)(?: a)? )?(?:(?:la|el) )?(?:$SONG )?anterior", "atras",
                "(?:vuelve|volver|regresa|regresar)(?: (?:a la|a el|al|la|el|una))?(?: $SONG)?",
            ),
            // Radio before "pon …" and "abre …": "pon la radio" is not a song.
            pattern("$RADIO_START(?:radio|fm)(?: fm)?(?: (?:en|a|al|en la|en el))? (?<freq>.+)") { s -> radio(s.folded("freq")) },
            phrases(Command.Radio(null), "$RADIO_START(?:radio|fm)"),
            pattern("(?<freq>.+ (?:punto|puntos|coma) .+)") { s -> radio(s.folded("freq")) },
            phrases(Command.Play, PLAY_ANYTHING),
            phrases(Command.PlaySearch("", MusicApp.SPOTIFY), "$PLAY_ANYTHING (?:en|por) spotify"),
            pattern(
                "(?:pon|ponme|pone|ponga|poner|toca|tocar|toque|tocame|reproduce|reproducir|reproduzca|" +
                    "quiero (?:oir|escuchar)|escucha|escuchar)" +
                    "(?: (?:a|al|la|el|las|los|un|una|unos|unas|de|del|musica|canciones|cancion|algo))*" +
                    " (?<query>.+?)(?<spotify> (?:en|por) spotify)?",
            ) { s -> Command.PlaySearch(s.text("query"), MusicApp.SPOTIFY.takeIf { s.folded("spotify").isNotEmpty() }) },
            pattern("$NAV_VERB$NAV_PREP?(?: (?:la|el|mi))* (?<place>casa|trabajo|oficina|chamba|empresa)") { s ->
                Command.NavigateSaved(if (s.folded("place") == "casa") SavedPlace.HOME else SavedPlace.WORK)
            },
            pattern("$NAV_VERB$NAV_PREP$ARTICLE (?<dest>.+)") { s -> Command.Navigate(s.text("dest")) },
            pattern(
                "(?:llama|llamar|llame|llamale|marca|marcar|marque|marcale|telefonea|haz una llamada|hacer una llamada)" +
                    "(?: (?:a|al|para|con))* (?<contact>.+)",
            ) { s -> Command.Call(s.text("contact")) },
            pattern(
                "(?:abre|abrir|abra|abreme|inicia|iniciar|inicie|ejecuta|ejecutar|ejecute|muestra|mostrar|muestre|" +
                    "muestrame|entra|entrar|entre|lanza|lanzar)" +
                    "(?: (?:el|la|en))?(?: (?:aplicacion|app|programa))?(?: (?:de|del|el|la))? (?<app>.+)",
            ) { s -> Command.OpenApp(s.text("app")) },
        ),
    )

    override val appAliases = mapOf(
        "configuracion" to "settings",
        "ajustes" to "settings",
        "mapas" to "maps",
        "mapa" to "maps",
        "musica" to "music",
        "camara" to "camera",
        // The QF unit's camera apps (docs/FINDINGS.md).
        "camara de reversa" to "aux",
        "camara trasera" to "aux",
        "camara frontal" to "front camera",
        "camara delantera" to "front camera",
        "camara 360" to "360 panorama",
        "camara trescientos sesenta" to "360 panorama",
        "trescientos sesenta" to "360 panorama",
        "telefono" to "phone",
        "navegador" to "browser",
    )

    override val phrases = object : Phrases {
        override fun didNotUnderstand() = "No entendí."
        override fun error() = "Algo salió mal."
        override fun cancelled() = "Está bien."
        override fun callsNotReady() = "Todavía no puedo hacer llamadas."
        override fun noSavedPlace(place: SavedPlace) = when (place) {
            SavedPlace.HOME -> "Todavía no guardaste la dirección de tu casa."
            SavedPlace.WORK -> "Todavía no guardaste la dirección del trabajo."
        }
        override fun noNavApp() = "No encontré Waze ni Google Maps."
        override fun navigatingTo(destination: String) = "Rumbo a $destination."
        override fun navigatingToSaved(place: SavedPlace) = when (place) {
            SavedPlace.HOME -> "Vamos a casa."
            SavedPlace.WORK -> "Vamos al trabajo."
        }
        override fun playing(query: String) = "Reproduciendo $query."
        override fun noMusicApp() = "No encontré una aplicación de música."
        override fun notInLibrary(query: String) = "No encontré $query en la música del estéreo."
        override fun musicAppUnavailable(name: String) = "$name no está instalado o está desactivado."
        override fun volume(percent: Int) = "Volumen al $percent por ciento."
        override fun appNotFound(name: String) = "No encontré la aplicación $name."
        override fun opening(name: String) = "Abriendo $name."
        override fun needsBackgroundPermission() =
            "Necesito permiso para abrir aplicaciones en segundo plano. Abre Retrobrax Vox para activarlo."
        override fun noRadioApp() = "No encontré la aplicación de radio."
        override fun radioCannotTune(tenthsMhz: Int) =
            "Abriendo la radio. Todavía no puedo sintonizar ${tenthsMhz / 10}.${tenthsMhz % 10} en este estéreo."
        override fun tuningRadio(tenthsMhz: Int) = "Sintonizando ${tenthsMhz / 10}.${tenthsMhz % 10}."
        override fun volumeUnchanged() = "No pude cambiar el volumen de este estéreo."
    }
}
