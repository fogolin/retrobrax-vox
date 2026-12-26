// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.bench

import android.content.Context
import com.retrobrax.vox.stt.CaptureStore
import java.io.File
import org.json.JSONObject

/** A phrase the driver reads, or a synthetic voice does. */
data class Clip(val set: String, val id: String, val want: String, val wav: File) {
    /** 16 kHz mono 16-bit, as [CaptureStore.writeWav] writes it: a 44-byte header, then the samples. */
    fun samples(): ShortArray {
        val bytes = wav.readBytes()
        return ShortArray((bytes.size - HEADER) / 2) { i ->
            val at = HEADER + 2 * i
            ((bytes[at].toInt() and 0xFF) or (bytes[at + 1].toInt() shl 8)).toShort()
        }
    }

    private companion object {
        const val HEADER = 44
    }
}

/** One recognizer with so many threads: what one run of the measuring process does. */
data class Step(val model: File, val threads: Int) {
    val name: String get() = "${model.name}-$threads"
}

/**
 * The bench's folder on the unit, `Android/data/com.retrobrax.vox.bench/files`, which ADB can write and read:
 * - `models/<name>/`: a recognizer's files and its `model.json` (scripts/bench.sh writes it);
 * - `clips/<set>/<id>.wav` + `.txt` (what was meant): recorded here, or synthetic ones sent from the PC;
 * - `report/<model>-<threads>.json`: what [MeasureService] found.
 */
class BenchFiles(context: Context) {
    private val root = requireNotNull(context.getExternalFilesDir(null)) { "no external storage" }
    val models = File(root, "models").apply { mkdirs() }
    val clips = File(root, "clips").apply { mkdirs() }
    val reports = File(root, "report").apply { mkdirs() }

    fun steps(): List<Step> = models.listFiles { f -> File(f, "model.json").isFile }.orEmpty().sortedBy { it.name }
        .flatMap { model -> threadsFor(model).map { Step(model, it) } }

    /** Vosk works on one thread whatever it is told. */
    private fun threadsFor(model: File) = if (kind(model) == "vosk") listOf(1) else listOf(2, 4)

    private fun kind(model: File) = JSONObject(File(model, "model.json").readText()).getString("kind")

    /**
     * People's readings, or the synthetic clips while nobody has read. One from each set in turn:
     * stopped halfway, every set has been heard.
     */
    fun allClips(): List<Clip> {
        val dirs = clips.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }
        val sets = dirs.filter { it.name.startsWith("p") }.ifEmpty { dirs }.map { set ->
            set.listFiles { f -> f.extension == "wav" }.orEmpty().sortedBy { it.name }.mapNotNull { wav ->
                val want = File(set, "${wav.nameWithoutExtension}.txt")
                if (want.isFile) Clip(set.name, wav.nameWithoutExtension, want.readText().trim(), wav) else null
            }
        }
        return (0 until (sets.maxOfOrNull { it.size } ?: 0)).flatMap { i -> sets.mapNotNull { it.getOrNull(i) } }
    }

    /** "p1-engine-off-3" after two readings of "p1-engine-off". */
    fun nextSet(name: String): String = "$name-" + generateSequence(1) { it + 1 }.first { !File(clips, "$name-$it").exists() }

    fun saveClip(set: String, id: String, want: String, samples: ShortArray) {
        val dir = File(clips, set).apply { mkdirs() }
        File(dir, "$id.wav").outputStream().buffered().use { CaptureStore.writeWav(it, samples) }
        File(dir, "$id.txt").writeText(want)
    }

    fun report(step: Step): JSONObject? = File(reports, "${step.name}.json").takeIf { it.isFile }?.let { JSONObject(it.readText()) }

    /** Written beside, then moved: the screen never reads half a file. */
    fun save(name: String, report: JSONObject) {
        val part = File(reports, "$name.part")
        part.writeText(report.toString(1))
        part.renameTo(File(reports, "$name.json"))
    }

    fun clearReports() {
        reports.listFiles().orEmpty().forEach { it.delete() }
    }
}
