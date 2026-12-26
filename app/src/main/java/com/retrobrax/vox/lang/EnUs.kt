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

/** US English. Patterns are folded text ("let's" arrives as "let s"). */
internal object EnUs : LanguagePack {
    override val id = "en-US"
    override val locale: Locale = Locale.forLanguageTag(id)
    override val displayName = "English (US)"

    override val wakePhrases = listOf("hey vox", "ok vox", "okay vox")

    override val numbers = NumberWords(
        values = mapOf(
            "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6,
            "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12,
            "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17,
            "eighteen" to 18, "nineteen" to 19, "twenty" to 20, "thirty" to 30, "forty" to 40,
            "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
        ),
        hundred = setOf("hundred"),
        connectors = setOf("a", "and"),
        suffixes = listOf("percent", "per cent"),
        maximum = setOf("max", "maximum", "full"),
        minimum = setOf("min", "minimum"),
        points = setOf("point", "dot"),
    )

    private const val NAV_VERB = "(?:navigate|take me|bring me|get me|drive|go|head|route|directions|get directions)"
    private const val PLAY_ANYTHING = "(?:play|resume|continue|unpause)(?: (?:the )?(?:music|song|it))?"
    private const val RADIO_START =
        "(?:(?:turn on|switch on|put on|play|open|tune|tune in|switch|change)(?: (?:to|in to|into))?(?: (?:the|my))? )?"

    private fun radio(frequency: String) = numbers.tenths(frequency)?.takeIf { it in Command.Radio.FM }?.let { Command.Radio(it) }

    override val rules = RuleSet(
        fillerPrefixes = listOf(
            "please", "can you", "could you", "would you", "will you", "hey vox", "ok vox", "okay vox", "vox",
        ),
        fillerSuffixes = listOf("please", "thanks", "thank you", "now"),
        rules = listOf(
            phrases(Command.Cancel, "cancel", "never mind", "nevermind", "forget it", "nothing", "stop listening", "no"),
            phrases(Command.Mute, "mute(?: it)?", "silence", "sound off", "mute the (?:sound|volume|audio)"),
            phrases(
                Command.VolumeUp,
                "volume up", "louder", "turn (?:it |the volume |the music )?up", "turn up the (?:volume|music)",
                "(?:increase|raise) (?:the )?volume",
            ),
            phrases(
                Command.VolumeDown,
                "volume down", "quieter", "softer", "turn (?:it |the volume |the music )?down",
                "turn down the (?:volume|music)", "(?:decrease|lower|reduce) (?:the )?volume",
            ),
            pattern("(?:(?:set|put|change|turn) (?:the )?)?volume(?: (?:to|at))? (?<level>.+)") { s ->
                numbers.level(s.folded("level"))?.let(Command::VolumeSet)
            },
            phrases(Command.Pause, "(?:pause|stop|hold)(?: (?:the )?(?:music|song|playback|it))?"),
            phrases(Command.Next, "(?:next|skip)(?: (?:this )?(?:song|track|one))?"),
            phrases(Command.Previous, "previous(?: (?:song|track))?", "go back", "back", "last (?:song|track)"),
            // Radio before "play …" and "open …".
            pattern("$RADIO_START(?:radio|fm)(?: (?:station|fm))?(?: (?:to|at|on))? (?<freq>.+)") { s -> radio(s.folded("freq")) },
            phrases(Command.Radio(null), "$RADIO_START(?:radio|fm)(?: on)?", "turn the radio on"),
            pattern("(?:tune(?: in)?(?: to)? |fm )?(?<freq>.+ (?:point|dot) .+)") { s -> radio(s.folded("freq")) },
            phrases(Command.Play, PLAY_ANYTHING),
            phrases(Command.PlaySearch("", MusicApp.SPOTIFY), "$PLAY_ANYTHING on spotify"),
            pattern(
                "(?:play|put on|listen to|i want to hear)(?: (?:some|the|a|an|me|music by|songs by|something by))*" +
                    " (?<query>.+?)(?<spotify> on spotify)?",
            ) { s -> Command.PlaySearch(s.text("query"), MusicApp.SPOTIFY.takeIf { s.folded("spotify").isNotEmpty() }) },
            pattern("$NAV_VERB(?: back)?(?: (?:to|towards))?(?: (?:my|the))? (?<place>home|house|work|office|job)") { s ->
                Command.NavigateSaved(if (s.folded("place") in setOf("home", "house")) SavedPlace.HOME else SavedPlace.WORK)
            },
            pattern("$NAV_VERB (?:to|towards|for)(?: the)? (?<dest>.+)") { s -> Command.Navigate(s.text("dest")) },
            pattern("(?:call|phone|dial|ring)(?: to)? (?<contact>.+)") { s -> Command.Call(s.text("contact")) },
            pattern("(?:open|launch|start|run|show)(?: (?:the|my))?(?: (?:app|application))? (?<app>.+?)(?: app)?") { s ->
                Command.OpenApp(s.text("app"))
            },
        ),
    )

    override val appAliases = mapOf(
        "gps" to "maps",
        "navigation" to "maps",
        // The QF unit's camera apps (docs/FINDINGS.md).
        "rear camera" to "aux",
        "reverse camera" to "aux",
        "backup camera" to "aux",
        "360 camera" to "360 panorama",
        "three sixty camera" to "360 panorama",
        "camera three sixty" to "360 panorama",
        "three sixty" to "360 panorama",
    )

    override val phrases = object : Phrases {
        override fun didNotUnderstand() = "Sorry, I didn't get that."
        override fun error() = "Something went wrong."
        override fun cancelled() = "Okay."
        override fun callsNotReady() = "I can't make calls yet."
        override fun noSavedPlace(place: SavedPlace) = when (place) {
            SavedPlace.HOME -> "You haven't saved a home address yet."
            SavedPlace.WORK -> "You haven't saved a work address yet."
        }
        override fun noNavApp() = "I couldn't find Waze or Google Maps."
        override fun navigatingTo(destination: String) = "Navigating to $destination."
        override fun navigatingToSaved(place: SavedPlace) = when (place) {
            SavedPlace.HOME -> "Heading home."
            SavedPlace.WORK -> "Heading to work."
        }
        override fun playing(query: String) = "Playing $query."
        override fun noMusicApp() = "I couldn't find a music app."
        override fun notInLibrary(query: String) = "I couldn't find $query in this unit's music."
        override fun musicAppUnavailable(name: String) = "$name isn't installed, or it's turned off."
        override fun volume(percent: Int) = "Volume at $percent percent."
        override fun appNotFound(name: String) = "I couldn't find an app called $name."
        override fun opening(name: String) = "Opening $name."
        override fun needsBackgroundPermission() =
            "I need permission to open apps in the background. Open Retrobrax Vox to turn it on."
        override fun noRadioApp() = "I couldn't find the radio app."
        override fun radioCannotTune(tenthsMhz: Int) =
            "Opening the radio. I can't tune it to ${tenthsMhz / 10}.${tenthsMhz % 10} on this unit yet."
        override fun tuningRadio(tenthsMhz: Int) = "Tuning to ${tenthsMhz / 10}.${tenthsMhz % 10}."
        override fun volumeUnchanged() = "I couldn't change this unit's volume."
    }
}
