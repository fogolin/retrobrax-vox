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

    @Test fun one_decimal() {
        assertEquals(891, pt.tenths("oitenta e nove ponto um"))
        assertEquals(947, pt.tenths("noventa e quatro virgula sete"))
        assertEquals(1011, pt.tenths("cento e um ponto um"))
        assertEquals(891, pt.tenths("89 1")) // "89.1" once cleaned
        assertEquals(1015, en.tenths("one hundred one point five"))
        assertEquals(891, en.tenths("eighty nine dot one"))
        assertNull(pt.tenths("oitenta e nove pontos")) // the decimal was lost
        assertNull(pt.tenths("oitenta e nove"))
        assertNull(pt.tenths("oitenta ponto dez"))
        assertNull(pt.tenths("a de oitenta ponto um"))
    }

    @Test fun spanish() {
        val es = Languages.ES_419.numbers
        assertEquals(25, es.parse("veinticinco"))
        assertEquals(45, es.parse("cuarenta y cinco"))
        assertEquals(16, es.parse("dieciseis"))
        assertEquals(100, es.parse("cien"))
        assertEquals(120, es.parse("ciento veinte"))
        assertEquals(60, es.level("sesenta por ciento"))
        assertEquals(100, es.level("maximo"))
        assertEquals(0, es.level("minimo"))
        assertNull(es.parse("quizas"))
        assertEquals(891, es.tenths("ochenta y nueve punto uno"))
        assertEquals(947, es.tenths("noventa y cuatro coma siete"))
    }

    @Test fun digits_and_clamping() {
        assertEquals(42, en.parse("42"))
        assertEquals(100, en.level("250"))
        assertNull(en.parse("123456"))
    }
}
