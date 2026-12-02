// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.stt

import java.io.DataOutputStream
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Diagnostic recordings: what the microphone gave for each command, as a 16 kHz
 * mono WAV, with a text file of what was heard and the mic settings. Off unless
 * the driver turns it on; kept in the app's own storage, the newest [keep] only,
 * so they can be replayed on a PC (docs/operations/TESTING.md, "Listening bench").
 */
class CaptureStore(private val dir: File, private val keep: Int = DEFAULT_KEEP) {

    /** Writes [samples] and [notes]; returns the WAV. */
    fun save(samples: ShortArray, notes: List<Pair<String, String>>, now: Long = System.currentTimeMillis()): File {
        dir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(Date(now))
        val wav = File(dir, "vox-$stamp.wav")
        wav.outputStream().buffered().use { writeWav(it, samples) }
        File(dir, "vox-$stamp.txt").writeText(notes.joinToString("") { (k, v) -> "$k: ${v.replace('\n', ' ')}\n" })
        prune()
        return wav
    }

    fun clear() {
        dir.listFiles()?.filter { it.name.startsWith("vox-") }?.forEach(File::delete)
    }

    private fun prune() {
        val wavs = dir.listFiles { f -> f.name.startsWith("vox-") && f.name.endsWith(".wav") }?.sortedBy { it.name } ?: return
        wavs.dropLast(keep).forEach { old ->
            old.delete()
            File(dir, old.name.removeSuffix(".wav") + ".txt").delete()
        }
    }

    companion object {
        const val DEFAULT_KEEP = 20
        const val RATE = 16_000

        /** A 16-bit mono PCM WAV at [RATE]. */
        fun writeWav(out: OutputStream, samples: ShortArray) {
            val bytes = samples.size * 2
            val data = DataOutputStream(out)
            fun int(v: Int) = data.writeInt(Integer.reverseBytes(v))
            fun short(v: Int) = data.writeShort(java.lang.Short.reverseBytes(v.toShort()).toInt())
            data.writeBytes("RIFF")
            int(36 + bytes)
            data.writeBytes("WAVEfmt ")
            int(16) // fmt chunk size
            short(1) // PCM
            short(1) // mono
            int(RATE)
            int(RATE * 2) // byte rate
            short(2) // block align
            short(16) // bits per sample
            data.writeBytes("data")
            int(bytes)
            for (v in samples) short(v.toInt())
            data.flush()
        }
    }
}
