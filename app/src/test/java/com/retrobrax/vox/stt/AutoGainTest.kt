// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.stt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoGainTest {
    private fun tone(peak: Int, n: Int = 1600) = ShortArray(n) { i -> if (i % 2 == 0) peak.toShort() else (-peak).toShort() }

    @Test fun quiet_mic_raised_up_to_the_ceiling() {
        val gain = AutoGain(maxGain = 8f)
        val buffer = tone(500) // -36 dBFS
        assertEquals(-36.3f, gain.process(buffer, buffer.size), 0.1f)
        assertEquals(8f, gain.gain, 0.001f)
        assertEquals(4000, AutoGain.peak(buffer, buffer.size))
    }

    @Test fun loud_speech_never_clips() {
        val gain = AutoGain()
        repeat(50) { gain.process(tone(100), 1600) } // silence: the gain sits at its ceiling
        val loud = tone(12_000)
        gain.process(loud, loud.size)
        assertTrue(AutoGain.peak(loud, loud.size) <= AutoGain.TARGET_PEAK.toInt())
        assertTrue(gain.gain < 1.5f)
    }

    @Test fun rises_slowly_after_speech() {
        val gain = AutoGain()
        gain.process(tone(8_192), 1600) // -12 dBFS: 2x
        assertEquals(2f, gain.gain, 0.01f)
        gain.process(tone(500), 1600)
        assertEquals(2f / 0.95f, gain.gain, 0.01f) // one step, not straight to 8x
        repeat(100) { gain.process(tone(500), 1600) }
        assertEquals(8f, gain.gain, 0.001f)
    }

    @Test fun never_below_one() {
        val gain = AutoGain()
        val full = tone(Short.MAX_VALUE.toInt())
        gain.process(full, full.size)
        assertEquals(1f, gain.gain, 0f)
        assertEquals(Short.MAX_VALUE, full[0])
    }

    @Test fun only_the_first_n_samples() {
        val buffer = tone(500)
        AutoGain().process(buffer, 10)
        assertEquals(4000.toShort(), buffer[0])
        assertEquals(500.toShort(), buffer[10])
    }

    @Test fun dbfs() {
        assertEquals(AutoGain.SILENCE_DB, AutoGain.dbfs(0), 0f)
        assertEquals(0f, AutoGain.dbfs(32_768), 0.001f)
        assertEquals(-6.02f, AutoGain.dbfs(16_384), 0.01f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun ceiling_at_least_one() {
        AutoGain(maxGain = 0.5f)
    }
}
