// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppMatcherTest {
    private val apps = listOf("Waze", "Maps", "Spotify", "YouTube Music", "Rádio", "360 Camera", "Settings")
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
    }

    @Test fun no_match() {
        assertNull(AppMatcher.best("netflix", apps))
    }
}
