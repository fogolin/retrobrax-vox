// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MusicMatcherTest {
    private var files = 0
    private fun track(title: String?, artist: String?, file: String = "${files++}.mp3") = Track.of(title, artist, "/sdcard/Music/$file")

    private val library = listOf(
        track("Tempo Perdido", "Legião Urbana"),
        track("Tempo Perdido (Ao Vivo)", "Legião Urbana"),
        track("Pais e Filhos", "Legião Urbana"),
        track("Enter Sandman", "Metallica"),
        track("Nothing Else Matters", "Metallica"),
        track("Amor I Love You", "Marisa Monte"),
        track("Amor", "Cássia Eller"),
        track("Fix You", "Coldplay"),
        track("Black Sabbath", "Black Sabbath"),
        track("Paranoid", "Black Sabbath"),
        track("(I Can't Get No) Satisfaction", "The Rolling Stones"),
        track("Mas, Que Nada!", "Jorge Ben Jor"),
        track("Além do Horizonte", "Roberto Carlos"),
    )

    private fun find(spoken: String, seed: Int = 1) = MusicMatcher.best(spoken, library, Random(seed))

    @Test fun by_title() {
        assertEquals("Pais e Filhos", find("pais e filhos")?.title)
        assertEquals("Mas, Que Nada!", find("mas que nada")?.title)
        assertEquals("Além do Horizonte", find("alem do horizonte")?.title)
        // The studio take before "(Ao Vivo)", unless it is asked for.
        assertEquals("Tempo Perdido", find("tempo perdido")?.title)
        assertEquals("Tempo Perdido (Ao Vivo)", find("tempo perdido ao vivo")?.title)
        // The whole name before a longer one that has it.
        assertEquals("Amor", find("amor")?.title)
        assertEquals("Amor I Love You", find("amor i love you")?.title)
        // With and without what is in brackets.
        assertEquals("The Rolling Stones", find("satisfaction")?.artist)
        assertEquals("The Rolling Stones", find("i can't get no satisfaction")?.artist)
    }

    @Test fun by_title_and_artist() {
        assertEquals("Pais e Filhos", find("pais e filhos da legião urbana")?.title)
        assertEquals("Pais e Filhos", find("legião urbana pais e filhos")?.title)
        assertEquals("Nothing Else Matters", find("nothing else matters by metallica")?.title)
    }

    @Test fun by_artist_any_of_their_songs() {
        val heard = (1..40).mapNotNull { find("legião urbana", it) }
        assertTrue(heard.all { it.artist == "Legião Urbana" })
        assertEquals(3, heard.toSet().size)
        assertEquals("Jorge Ben Jor", find("jorge ben")?.artist)
        // The band before its song of the same name.
        assertEquals(setOf("Black Sabbath", "Paranoid"), (1..40).mapNotNull { find("black sabbath", it)?.title }.toSet())
    }

    @Test fun misheard() {
        assertEquals("Metallica", find("metálica")?.artist)
        assertEquals("Legião Urbana", find("região urbana")?.artist)
        assertEquals("Coldplay", find("cold play")?.artist)
        assertEquals("Enter Sandman", find("enter sand man")?.title)
    }

    @Test fun nothing_like_it() {
        assertNull(find("chitãozinho e xororó"))
        assertNull(find("roberto leal")) // half a name is not a match
        assertNull(find("jorge e mateus"))
        assertNull(find(""))
        assertNull(MusicMatcher.best("amor", emptyList()))
    }

    @Test fun library_rows_are_tidied() {
        fun of(title: String?, artist: String?, path: String = "/x/file.mp3") = Track.of(title, artist, path).let { it.title to it.artist }
        assertEquals("Tempo Perdido" to "Legião Urbana", of("Tempo Perdido", " Legião Urbana "))
        // No tags: the name says it all.
        assertEquals("Tempo Perdido" to "Legião Urbana", of(null, "<unknown>", "/x/01 - Legião Urbana - Tempo Perdido.mp3"))
        assertEquals("Tempo Perdido" to "", of("", null, "/x/01-Tempo_Perdido.MP3"))
        assertEquals("Tempo Perdido" to "", of("12. Tempo Perdido.flac", ""))
        // Numbers that are part of the name stay.
        assertEquals("99 Red Balloons" to "Nena", of("99 Red Balloons", "Nena"))
        assertEquals("7-Eleven" to "X", of("7-Eleven", "X"))
        assertEquals("007" to "X", of("007", "X"))
        // A tagged artist: the dash is the title's own.
        assertEquals("Ao Vivo - Parte 1" to "X", of("Ao Vivo - Parte 1", "X"))
        assertEquals("/x/a#1.mp3", Track.of(null, null, "/x/a#1.mp3").path)
    }

    @Test fun said_back() {
        assertEquals("Tempo Perdido, Legião Urbana", track("Tempo Perdido (Ao Vivo) [Remastered 2010]", "Legião Urbana").spoken)
        assertEquals("Amor", track("Amor", null).spoken)
        assertEquals("(Intro)", track("(Intro)", null).spoken)
    }
}
