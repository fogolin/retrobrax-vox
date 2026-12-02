// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextNormalizerTest {
    @Test fun clean_and_fold() {
        assertEquals("toca legião urbana", TextNormalizer.clean("  Toca, LEGIÃO   Urbana! "))
        assertEquals("toca legiao urbana", TextNormalizer.fold("Toca, LEGIÃO Urbana!"))
        assertEquals("forty five", TextNormalizer.clean("forty-five"))
        assertEquals("acao coracao", TextNormalizer.fold("ação coração"))
        assertEquals("", TextNormalizer.fold("?!"))
    }

    @Test fun clean_and_folded_stay_aligned() {
        val u = Utterance.of("Me leva até São João, por favor")
        assertEquals(u.clean.length, u.folded.length)
        assertEquals("me leva ate sao joao por favor", u.folded)
        val start = u.folded.indexOf("sao")
        assertEquals("são joão", u.slice(start until start + "sao joao".length).clean)
    }

    @Test fun empty() {
        assertTrue(Utterance.of("   ").isEmpty())
    }
}
