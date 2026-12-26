// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

import com.retrobrax.vox.lang.Languages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordTest {
    private val pt = WakeWord(Languages.PT_BR.wakePhrases)
    private val en = WakeWord(Languages.EN_US.wakePhrases)

    @Test fun grammar() {
        assertEquals("[\"oi vox\",\"ok vox\",\"ei vox\",\"hei vox\",\"[unk]\"]", pt.grammarJson)
        assertEquals("[\"hey vox\",\"ok vox\",\"okay vox\",\"[unk]\"]", en.grammarJson)
    }

    @Test fun detection() {
        assertTrue(pt.heardIn("ei vox"))
        assertTrue(pt.heardIn("oi vox"))
        // What the grammar recognizer gives when it swallows "ei": not a trigger on its own.
        assertFalse(pt.heardIn("vox"))
        assertTrue(pt.heardIn("[unk] ok vox"))
        assertTrue(en.heardIn("Hey, Vox!"))
        assertFalse(en.heardIn("[unk]"))
        assertFalse(en.heardIn("hey voxel"))
        assertFalse(pt.heardIn(""))
    }

    @Test(expected = IllegalArgumentException::class)
    fun needs_a_phrase() {
        WakeWord(listOf(" "))
    }

    @Test fun vosk_json() {
        assertEquals("ei vox", VoskJson.text("{\n  \"partial\" : \"ei vox\"\n}"))
        assertEquals("toca legião urbana", VoskJson.text("{\"text\" : \"toca legião urbana\"}"))
        assertEquals("a \"b\"", VoskJson.text("{\"text\" : \"a \\\"b\\\"\"}"))
        assertEquals("", VoskJson.text("{\"text\" : \"\"}"))
        assertEquals("", VoskJson.text(null))
        assertEquals("", VoskJson.text("garbage"))
    }

    @Test fun vosk_alternatives() {
        val json = """
            {"alternatives" : [{"confidence" : 162.4, "text" : "abril google maps"},
              {"confidence" : 161.0, "text" : "abre o google maps"},
              {"confidence" : 160.2, "text" : "abril google maps"},
              {"confidence" : 101.0, "text" : ""}]}
        """.trimIndent()
        assertEquals(listOf("abril google maps", "abre o google maps"), VoskJson.texts(json))
        assertEquals("abril google maps", VoskJson.text(json))
        assertEquals(listOf("pausa"), VoskJson.texts("{\"text\" : \"pausa\"}"))
        assertEquals(emptyList<String>(), VoskJson.texts("{\"text\" : \"\"}"))
        assertEquals(emptyList<String>(), VoskJson.texts(null))
    }
}
