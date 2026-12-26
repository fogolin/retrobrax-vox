// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppMatcherTest {
    private val apps = listOf("Waze", "Maps", "Spotify", "YouTube Music", "Rádio", "360 Camera", "Settings", "Deezer")
        .map { AppMatcher.Candidate(it, it) }

    @Test fun exact_and_alias() {
        assertEquals("Waze", AppMatcher.best("waze", apps))
        assertEquals("Maps", AppMatcher.best("google maps", apps))
        assertEquals("Rádio", AppMatcher.best("rádio", apps))
        assertEquals("Settings", AppMatcher.best("configurações", apps))
        assertEquals("360 Camera", AppMatcher.best("câmera", apps))
    }

    @Test fun misheard() {
        assertEquals("Waze", AppMatcher.best("uaze", apps))
        assertEquals("Spotify", AppMatcher.best("spotfy", apps))
        assertEquals("YouTube Music", AppMatcher.best("youtube mouse", apps))
    }

    /** Names the small pt model has no word for, as it writes them (PtBr.appAliases). */
    @Test fun out_of_vocabulary_names() {
        assertEquals("Waze", AppMatcher.best("quase", apps))
        assertEquals("Spotify", AppMatcher.best("suporte", apps))
        assertEquals("Spotify", AppMatcher.best("esporte fé", apps))
        assertEquals("Deezer", AppMatcher.best("dizer", apps))
    }

    /** The QF unit's camera launcher labels (docs/FINDINGS.md). */
    @Test fun qf_unit_cameras() {
        val qf = listOf("AUX", "Front Camera", "360 Panorama", "Rádio").map { AppMatcher.Candidate(it, it) }
        assertEquals("Front Camera", AppMatcher.best("câmera", qf))
        assertEquals("Front Camera", AppMatcher.best("câmera frontal", qf))
        assertEquals("AUX", AppMatcher.best("câmera de ré", qf))
        assertEquals("AUX", AppMatcher.best("rear camera", qf))
        assertEquals("360 Panorama", AppMatcher.best("câmera 360", qf))
        assertEquals("360 Panorama", AppMatcher.best("câmera trezentos e sessenta", qf))
        assertEquals("360 Panorama", AppMatcher.best("three sixty camera", qf))
        assertEquals("AUX", AppMatcher.best("cámara de reversa", qf))
        assertEquals("Front Camera", AppMatcher.best("cámara delantera", qf))
    }

    @Test fun no_match() {
        assertNull(AppMatcher.best("netflix", apps))
    }
}
