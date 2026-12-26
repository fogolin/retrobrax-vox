// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.bench

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder

/** The microphone as Vox opens it (VOICE_RECOGNITION, 16 kHz mono), raw: the gain is applied when measuring. */
class Mic : AutoCloseable {
    @SuppressLint("MissingPermission") // The screen asks before it makes one.
    private val record = AudioRecord(
        MediaRecorder.AudioSource.VOICE_RECOGNITION,
        RATE,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE),
    )

    init {
        check(record.state == AudioRecord.STATE_INITIALIZED) { "the microphone didn't open" }
        record.startRecording()
    }

    /** The next [seconds]; null when the microphone fails or [going] turns false. */
    fun take(seconds: Double, going: () -> Boolean): ShortArray? {
        val out = ShortArray((seconds * RATE).toInt())
        var at = 0
        while (at < out.size) {
            if (!going()) return null
            val n = record.read(out, at, minOf(RATE / 10, out.size - at))
            if (n <= 0) return null
            at += n
        }
        return out
    }

    override fun close() {
        record.stop()
        record.release()
    }

    companion object {
        const val RATE = 16_000
    }
}
