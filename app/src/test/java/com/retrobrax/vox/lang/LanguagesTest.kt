// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.lang

import com.retrobrax.vox.nlu.SavedPlace
import com.retrobrax.vox.nlu.TextNormalizer
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguagesTest {
    @Test fun ids_are_unique_bcp47_tags() {
        val ids = Languages.all.map { it.id }
        assertEquals(ids.toSet().size, ids.size)
        Languages.all.forEach { assertEquals(it.id, it.locale.toLanguageTag()) }
    }

    @Test fun lookup() {
        assertEquals(Languages.EN_US, Languages.byId("en-US"))
        assertEquals(Languages.PT_BR, Languages.byId("xx"))
        assertEquals(Languages.PT_BR, Languages.byId(null))
        assertEquals(Languages.PT_BR, Languages.forLocale(Locale.forLanguageTag("pt-PT")))
        assertEquals(Languages.EN_US, Languages.forLocale(Locale.GERMANY))
        assertEquals(Languages.ES_419, Languages.byId("es-419"))
        assertEquals(Languages.ES_419, Languages.forLocale(Locale.forLanguageTag("es-MX")))
        assertEquals(Languages.ES_419, Languages.forLocale(Locale.forLanguageTag("es-ES")))
    }

    @Test fun every_phrase_is_written() {
        for (pack in Languages.all) {
            val p = pack.phrases
            val all = listOf(
                p.didNotUnderstand(), p.error(), p.cancelled(), p.callsNotReady(), p.noNavApp(),
                p.navigatingTo("X"), p.playing("X"), p.noMusicApp(), p.notInLibrary("X"), p.musicAppUnavailable("X"), p.volume(50), p.appNotFound("X"),
                p.opening("X"), p.needsBackgroundPermission(), p.noRadioApp(), p.radioCannotTune(891), p.tuningRadio(891),
                p.volumeUnchanged(),
            ) + SavedPlace.entries.flatMap { listOf(p.noSavedPlace(it), p.navigatingToSaved(it)) }
            all.forEach { assertTrue("${pack.id}: blank phrase", it.isNotBlank()) }
            assertTrue(pack.displayName.isNotBlank())
        }
    }

    @Test fun frequencies_read_in_the_language() {
        assertTrue(Languages.PT_BR.phrases.radioCannotTune(891).contains("89,1"))
        assertTrue(Languages.EN_US.phrases.radioCannotTune(1015).contains("101.5"))
        assertTrue(Languages.PT_BR.phrases.tuningRadio(941).contains("94,1"))
        assertTrue(Languages.EN_US.phrases.tuningRadio(1080).contains("108.0"))
        assertTrue(Languages.ES_419.phrases.radioCannotTune(891).contains("89.1"))
        assertTrue(Languages.ES_419.phrases.tuningRadio(1015).contains("101.5"))
    }

    @Test fun aliases_are_keyed_by_folded_words() {
        for (pack in Languages.all) {
            pack.appAliases.keys.forEach { assertEquals(TextNormalizer.fold(it), it) }
        }
    }

    /** Wake words must be the ones scripts/models.txt lists (checked there against the real vocabulary). */
    @Test fun wake_words_are_in_the_model_vocabulary() {
        val file = listOf(File("../scripts/models.txt"), File("scripts/models.txt")).first { it.exists() }
        val vocab = file.readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.trim().split(Regex("\\s+")) }
            .associate { it[0] to it[3].split(',').toSet() }
        for (pack in Languages.all) {
            val known = vocab[pack.id] ?: error("${pack.id} missing from scripts/models.txt")
            assertTrue(pack.wakePhrases.isNotEmpty())
            for (phrase in pack.wakePhrases) {
                for (word in TextNormalizer.clean(phrase).split(' ')) {
                    assertTrue("${pack.id}: \"$word\" not in scripts/models.txt wake-words", word in known)
                }
            }
        }
    }
}
