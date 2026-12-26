// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.bench

import android.os.SystemClock
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.retrobrax.vox.nlu.VoskJson
import java.io.File
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

/**
 * What a recognizer wrote, best guess first. [duringMs]: work done while the phrase is still being
 * said (it has to stay under the phrase's own length); [afterMs]: the wait once it ends.
 */
data class Heard(val guesses: List<String>, val duringMs: Double, val afterMs: Double)

/** One loaded recognizer. Not closed on purpose: the process ends with it. */
fun interface Engine {
    fun hear(samples: ShortArray): Heard
}

object Engines {
    private const val RATE = 16_000

    /** 100 ms, as VoiceEngine reads the microphone. */
    private const val CHUNK = RATE / 10

    /** As VoiceEngine asks Vosk for. */
    private const val GUESSES = 3

    /** Loads what `model.json` describes; its values are file names in [dir]. */
    fun load(dir: File, threads: Int): Engine {
        val spec = JSONObject(File(dir, "model.json").readText())
        fun file(key: String) = File(dir, spec.getString(key)).path
        return when (val kind = spec.getString("kind")) {
            "vosk" -> vosk(dir)
            "transducer" -> offline(
                OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(file("encoder"), file("decoder"), file("joiner")),
                    modelType = "nemo_transducer",
                    tokens = file("tokens"),
                    numThreads = threads,
                ),
            )
            else -> error("unknown kind \"$kind\" in ${dir.name}/model.json")
        }
    }

    private fun vosk(dir: File): Engine {
        val model = Model(dir.path)
        return Engine { samples ->
            Recognizer(model, RATE.toFloat()).use { rec ->
                rec.setMaxAlternatives(GUESSES)
                val results = ArrayList<String>()
                val during = timed { samples.chunks { chunk -> if (rec.acceptWaveForm(chunk, chunk.size)) results += rec.result } }
                val after = timed { results += rec.finalResult }
                // As the app does: the first result with words in it.
                Heard(results.map { VoskJson.texts(it) }.firstOrNull { it.isNotEmpty() }.orEmpty(), during, after)
            }
        }
    }

    private fun offline(model: OfflineModelConfig): Engine {
        val recognizer = OfflineRecognizer(config = OfflineRecognizerConfig(modelConfig = model))
        return Engine { samples ->
            val stream = recognizer.createStream()
            var text = ""
            val after = timed {
                stream.acceptWaveform(samples.floats(), RATE)
                recognizer.decode(stream)
                text = recognizer.getResult(stream).text
            }
            stream.release()
            Heard(listOf(text.trim()).filter { it.isNotEmpty() }, 0.0, after)
        }
    }

    private inline fun timed(work: () -> Unit): Double {
        val from = SystemClock.elapsedRealtimeNanos()
        work()
        return (SystemClock.elapsedRealtimeNanos() - from) / 1e6
    }

    private inline fun ShortArray.chunks(each: (ShortArray) -> Unit) {
        for (from in indices step CHUNK) each(copyOfRange(from, minOf(from + CHUNK, size)))
    }

    private fun ShortArray.floats() = FloatArray(size) { this[it] / 32768f }
}
