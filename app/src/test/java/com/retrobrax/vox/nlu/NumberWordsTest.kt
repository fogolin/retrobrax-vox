// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

import com.retrobrax.vox.lang.Languages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberWordsTest {
    private val pt = Languages.PT_BR.numbers
    private val en = Languages.EN_US.numbers

    @Test fun portuguese() {
        assertEquals(25, pt.parse("vinte e cinco"))
        assertEquals(100, pt.parse("cem"))
        assertEquals(120, pt.parse("cento e vinte"))
        assertEquals(14, pt.parse("quatorze"))
        assertEquals(30, pt.level("trinta por cento"))
        assertEquals(100, pt.level("maximo"))
        assertEquals(0, pt.level("minimo"))
        assertNull(pt.parse("talvez"))
        assertNull(pt.parse(""))
    }

    @Test fun english() {
        assertEquals(45, en.parse("forty five"))
        assertEquals(100, en.parse("one hundred"))
        assertEquals(100, en.parse("a hundred"))
        assertEquals(100, en.level("full"))
        assertEquals(0, en.level("min"))
        assertNull(en.level("loud"))
    }

    @Test fun digits_and_clamping() {
        assertEquals(42, en.parse("42"))
        assertEquals(100, en.level("250"))
        assertNull(en.parse("123456"))
    }
}
