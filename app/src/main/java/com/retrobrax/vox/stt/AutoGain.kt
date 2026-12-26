// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.stt

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/**
 * Digital gain for a quiet microphone, applied before Vosk. Head-unit mics sit
 * far from the driver and the VOICE_RECOGNITION source applies no gain; at low
 * levels the small models drop words ("abre o google maps" → "o google maps"),
 * and the same audio raised 18 dB keeps them (docs/operations/TESTING.md,
 * "Listening bench"). The gain follows the loudest recent peak: it drops at once
 * when a buffer would pass [TARGET_PEAK] (no clipping) and rises slowly, about
 * 4.5 dB a second, never above [maxGain].
 */
class AutoGain(private val maxGain: Float = DEFAULT_MAX_GAIN) {
    init {
        require(maxGain >= 1f) { "maxGain below 1" }
    }

    private var envelope = TARGET_PEAK / maxGain

    /** The gain the last [process] used. */
    var gain = 1f
        private set

    /** Raises [buffer]'s first [n] samples in place; returns their peak before the gain, in dBFS. */
    fun process(buffer: ShortArray, n: Int): Float {
        val peak = peak(buffer, n)
        envelope = max(max(peak.toFloat(), envelope * RELEASE), TARGET_PEAK / maxGain)
        gain = min(maxGain, max(1f, TARGET_PEAK / envelope))
        if (gain > 1f) {
            for (i in 0 until n) buffer[i] = (buffer[i] * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return dbfs(peak)
    }

    companion object {
        /** 18 dB. */
        const val DEFAULT_MAX_GAIN = 8f

        /** Half of full scale, -6 dBFS. */
        const val TARGET_PEAK = 16_384f

        /** Envelope decay per 100 ms buffer: about -4.5 dB a second. */
        private const val RELEASE = 0.95f

        fun peak(buffer: ShortArray, n: Int): Int {
            var p = 0
            for (i in 0 until n) p = max(p, abs(buffer[i].toInt()))
            return p
        }

        /** Peak sample value → dBFS; silence reads [SILENCE_DB]. */
        fun dbfs(peak: Int): Float = if (peak <= 0) SILENCE_DB else max(SILENCE_DB, 20f * log10(peak / FULL_SCALE).toFloat())

        const val SILENCE_DB = -90f
        private const val FULL_SCALE = 32_768.0
    }
}
