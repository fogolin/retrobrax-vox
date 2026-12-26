// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.stt

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Test

class CaptureStoreTest {
    @Test fun wav_header_and_samples() {
        val out = ByteArrayOutputStream()
        CaptureStore.writeWav(out, shortArrayOf(1, -2, 300))
        val b = ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(44 + 6, b.capacity())
        assertEquals("RIFF", String(out.toByteArray(), 0, 4))
        assertEquals(36 + 6, b.getInt(4))
        assertEquals("WAVEfmt ", String(out.toByteArray(), 8, 8))
        assertEquals(1, b.getShort(20).toInt()) // PCM
        assertEquals(1, b.getShort(22).toInt()) // mono
        assertEquals(16_000, b.getInt(24))
        assertEquals(16, b.getShort(34).toInt())
        assertEquals("data", String(out.toByteArray(), 36, 4))
        assertEquals(6, b.getInt(40))
        assertEquals(listOf<Short>(1, -2, 300), listOf(b.getShort(44), b.getShort(46), b.getShort(48)))
    }

    @Test fun saves_notes_and_keeps_the_newest() {
        val dir = Files.createTempDirectory("captures").toFile()
        try {
            val store = CaptureStore(dir, keep = 2)
            repeat(3) { i -> store.save(ShortArray(10), listOf("heard" to "abre o\nwaze $i"), now = 1_000L * (i + 1)) }
            assertEquals(2, dir.listFiles()!!.count { it.name.endsWith(".wav") })
            val notes = dir.listFiles()!!.filter { it.name.endsWith(".txt") }.sortedBy { it.name }.map { it.readText() }
            assertEquals(listOf("heard: abre o waze 1\n", "heard: abre o waze 2\n"), notes) // the first one went

            store.clear()
            assertEquals(0, dir.list()!!.size)
        } finally {
            dir.deleteRecursively()
        }
    }
}
