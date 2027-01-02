// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.lang

import com.retrobrax.vox.nlu.NumberWords
import com.retrobrax.vox.nlu.RuleSet
import com.retrobrax.vox.nlu.SavedPlace
import java.util.Locale

/**
 * Everything one spoken language needs. Adding a language = one more pack in
 * [Languages.all], its Vosk model in scripts/models.txt, and its UI strings in
 * res/values-<lang>/ (docs/ARCHITECTURE.md "Adding a language").
 */
interface LanguagePack {
    /** BCP 47 tag; also the model folder name (assets/models/<id>). */
    val id: String

    /** Text-to-speech voice for replies. */
    val locale: Locale

    /** The language's name in itself, for the settings screen. */
    val displayName: String

    /** Wake phrases. Every word must be in the Vosk model's vocabulary (scripts/models.txt lists them). */
    val wakePhrases: List<String>

    val rules: RuleSet
    val numbers: NumberWords

    /** Spoken app name (folded) → a name the app's label is likely to use. */
    val appAliases: Map<String, String>

    val phrases: Phrases
}

/** Spoken replies. Every language implements every one, so a missing translation doesn't compile. */
interface Phrases {
    fun didNotUnderstand(): String
    fun error(): String
    fun cancelled(): String
    fun callsNotReady(): String
    fun noSavedPlace(place: SavedPlace): String
    fun noNavApp(): String
    fun navigatingTo(destination: String): String
    fun navigatingToSaved(place: SavedPlace): String
    fun playing(query: String): String
    fun noMusicApp(): String

    /** Nothing in the unit's own music answers to [query]. */
    fun notInLibrary(query: String): String

    /** The driver named a music app that isn't installed, or is turned off. */
    fun musicAppUnavailable(name: String): String
    fun volume(percent: Int): String
    fun appNotFound(name: String): String
    fun opening(name: String): String
    fun needsBackgroundPermission(): String
    fun noRadioApp(): String

    /** The radio app opened, but we can't tune it yet; [tenthsMhz] 891 = 89.1. */
    fun radioCannotTune(tenthsMhz: Int): String

    /** The radio is opening and being tuned to [tenthsMhz] (891 = 89.1). */
    fun tuningRadio(tenthsMhz: Int): String

    /** We asked Android to change the volume and nothing moved (the unit may own the volume). */
    fun volumeUnchanged(): String
}

object Languages {
    val PT_BR: LanguagePack = PtBr
    val EN_US: LanguagePack = EnUs
    val ES_419: LanguagePack = Es419

    /** Order matters to the all-language parser (tests): first match wins. */
    val all: List<LanguagePack> = listOf(PT_BR, EN_US, ES_419)

    fun byId(id: String?): LanguagePack = all.firstOrNull { it.id == id } ?: PT_BR

    /** The pack for a device locale: Portuguese for any "pt", Spanish for any "es", else English. */
    fun forLocale(locale: Locale): LanguagePack = when (locale.language) {
        "pt" -> PT_BR
        "es" -> ES_419
        else -> EN_US
    }

    val appAliases: Map<String, String> = all.fold(emptyMap()) { acc, pack -> acc + pack.appAliases }
}
