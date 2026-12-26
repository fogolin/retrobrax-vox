// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.stt

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.retrobrax.vox.nlu.VoskJson
import com.retrobrax.vox.nlu.WakeWord
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import org.vosk.Model
import org.vosk.Recognizer

/**
 * Owns the microphone and both recognizers on one audio thread:
 * - WAKE: a recognizer restricted to the wake phrases (cheap, always on);
 * - COMMAND: the full-vocabulary recognizer, for one utterance;
 * - MUTED: mic open, audio dropped (while we speak, so replies don't trigger us);
 * - IDLE: mic released (push-to-talk only, or during a phone call: Android's audio mode,
 *   or [setExternalCall]).
 *
 * Audio goes through [AutoGain] (when on) before either recognizer.
 * Callbacks arrive on the main thread.
 */
class VoiceEngine(
    context: Context,
    private val model: Model,
    private val wakeWord: WakeWord,
    private val config: Config,
    private val listener: Listener,
) {
    enum class Mode { IDLE, WAKE, COMMAND, MUTED }

    data class Config(
        /** A `MediaRecorder.AudioSource`; if the unit refuses it, VOICE_RECOGNITION then MIC are tried. */
        val audioSource: Int = MediaRecorder.AudioSource.VOICE_RECOGNITION,
        val autoGain: Boolean = true,
        /** Hand each command's raw audio to [Listener.onCommand] (diagnostic recordings). */
        val keepAudio: Boolean = false,
    )

    /** Raw mic audio, before the gain: [preRoll] samples from before the command (the wake phrase), then the command. */
    class Recording(val samples: ShortArray, val preRoll: Int)

    interface Listener {
        fun onWake()

        /**
         * One utterance: the recognizer's guesses, best first; empty when nothing was
         * said before the timeout. [audio] only with [Config.keepAudio].
         */
        fun onCommand(hypotheses: List<String>, audio: Recording?)
        fun onPartial(text: String)

        /** About five times a second while the mic is open: the mic's peak in dBFS (before the gain) and the gain. */
        fun onLevel(peakDb: Float, gain: Float)
        fun onMicUnavailable(inCall: Boolean)
        fun onMicBack()
        fun onFailure(error: Throwable)
    }

    private val appContext = context.applicationContext
    private val audio = appContext.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val requested = AtomicReference(Mode.IDLE)

    @Volatile private var running = false
    @Volatile private var externalCall = false
    private var worker: Thread? = null

    fun start(mode: Mode) {
        check(!running) { "already started" }
        requested.set(mode)
        running = true
        worker = thread(name = "vox-audio") { loop() }
    }

    fun setMode(mode: Mode) = requested.set(mode)

    /** A call Android's audio mode doesn't show (a vendor Bluetooth module): treated like one it does. */
    fun setExternalCall(active: Boolean) {
        externalCall = active
    }

    /** Stops the audio thread and waits for it (the caller then closes the model). */
    fun stop() {
        running = false
        worker?.join(STOP_TIMEOUT_MS)
        worker = null
    }

    private fun loop() {
        var record: AudioRecord? = null
        try {
            Recognizer(model, RATE.toFloat(), wakeWord.grammarJson).use { wake ->
                Recognizer(model, RATE.toFloat()).use { command ->
                    command.setMaxAlternatives(MAX_ALTERNATIVES)
                    val buffer = ShortArray(RATE / 10)
                    val gain = if (config.autoGain) AutoGain() else null
                    var levelPeak = AutoGain.SILENCE_DB
                    var levelBuffers = 0
                    var current = Mode.IDLE
                    var commandStart = 0L
                    var heardSpeech = false
                    var inCall = false
                    var callCheck = 0L
                    var micDown = false

                    while (running) {
                        val now = SystemClock.elapsedRealtime()
                        if (now >= callCheck) {
                            val call = externalCall ||
                                audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION
                            if (call != inCall) {
                                inCall = call
                                if (call) post { listener.onMicUnavailable(inCall = true) } else post { listener.onMicBack() }
                            }
                            callCheck = now + CALL_CHECK_MS
                        }

                        val wanted = if (inCall) Mode.IDLE else requested.get()
                        if (wanted != current) {
                            when (wanted) {
                                Mode.WAKE -> wake.reset()
                                Mode.COMMAND -> {
                                    command.reset()
                                    commandStart = now
                                    heardSpeech = false
                                    recorder?.start()
                                }
                                else -> Unit
                            }
                            current = wanted
                        }

                        if (current == Mode.IDLE) {
                            record = release(record)
                            Thread.sleep(IDLE_SLEEP_MS)
                            continue
                        }
                        val mic = record ?: openMic()
                        if (mic == null) {
                            if (!micDown) post { listener.onMicUnavailable(inCall = false) }
                            micDown = true
                            Thread.sleep(MIC_RETRY_MS)
                            continue
                        }
                        if (record == null) {
                            record = mic
                            if (micDown) post { listener.onMicBack() }
                            micDown = false
                        }

                        val n = mic.read(buffer, 0, buffer.size)
                        if (n <= 0) {
                            Log.w(TAG, "AudioRecord.read returned $n; reopening the mic")
                            record = release(record)
                            continue
                        }

                        recorder?.add(buffer, n, current)
                        // Not while we speak or beep: our own sound would hold the gain down.
                        val ownSound = current == Mode.MUTED || (current == Mode.COMMAND && now - commandStart < EARCON_SKIP_MS)
                        val peakDb = if (gain != null && !ownSound) {
                            gain.process(buffer, n)
                        } else {
                            AutoGain.dbfs(AutoGain.peak(buffer, n))
                        }
                        levelPeak = maxOf(levelPeak, peakDb)
                        if (++levelBuffers == LEVEL_BUFFERS) {
                            val level = levelPeak
                            val g = gain?.gain ?: 1f
                            post { listener.onLevel(level, g) }
                            levelPeak = AutoGain.SILENCE_DB
                            levelBuffers = 0
                        }

                        when (current) {
                            Mode.WAKE -> {
                                val final = wake.acceptWaveForm(buffer, n)
                                val text = VoskJson.text(if (final) wake.result else wake.partialResult)
                                if (wakeWord.heardIn(text) && requested.compareAndSet(Mode.WAKE, Mode.COMMAND)) {
                                    wake.reset()
                                    post { listener.onWake() }
                                }
                            }
                            Mode.COMMAND -> {
                                val elapsed = now - commandStart
                                if (elapsed < EARCON_SKIP_MS) continue // our own beep
                                val final = command.acceptWaveForm(buffer, n)
                                val texts = when {
                                    final -> VoskJson.texts(command.result)
                                    elapsed > MAX_UTTERANCE_MS -> VoskJson.texts(command.finalResult)
                                    else -> null
                                }
                                if (texts == null) {
                                    val partial = VoskJson.text(command.partialResult)
                                    if (partial.isNotEmpty()) {
                                        heardSpeech = true
                                        post { listener.onPartial(partial) }
                                    } else if (!heardSpeech && elapsed > NO_SPEECH_TIMEOUT_MS) {
                                        deliver(emptyList())
                                    }
                                } else if (texts.isNotEmpty() || heardSpeech || elapsed > NO_SPEECH_TIMEOUT_MS) {
                                    deliver(texts)
                                }
                            }
                            else -> Unit // MUTED: keep the mic warm, drop the audio
                        }
                    }
                }
            }
        } catch (e: InterruptedException) {
            Log.d(TAG, "Audio thread interrupted", e)
        } catch (e: Exception) {
            Log.e(TAG, "Audio thread failed", e)
            post { listener.onFailure(e) }
        } finally {
            release(record)
        }
    }

    private fun deliver(texts: List<String>) {
        if (requested.compareAndSet(Mode.COMMAND, Mode.MUTED)) {
            val audio = recorder?.finish()
            post { listener.onCommand(texts, audio) }
        }
    }

    /** The configured source, else the ones every unit should have. */
    private fun openMic(): AudioRecord? {
        val sources = listOf(config.audioSource, MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC).distinct()
        for (source in sources) {
            val record = openMic(source) ?: continue
            if (source != config.audioSource) Log.w(TAG, "Audio source ${config.audioSource} refused; using $source")
            return record
        }
        return null
    }

    private fun openMic(source: Int): AudioRecord? {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException("RECORD_AUDIO not granted")
        }
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = AudioRecord(
            source,
            RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(min, RATE * 2 / 2), // at least half a second
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return null
        }
        record.startRecording()
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            record.release()
            return null
        }
        return record
    }

    // Only the audio thread touches it.
    private val recorder = if (config.keepAudio) CommandRecorder() else null

    /** Keeps the last seconds before a command (the wake phrase) and the command itself, raw. */
    private class CommandRecorder {
        private val preRoll = ArrayDeque<ShortArray>()
        private val samples = ShortArray(RATE * MAX_RECORDING_S)
        private var length = 0
        private var preRollLength = 0
        private var recording = false

        fun add(buffer: ShortArray, n: Int, mode: Mode) {
            when (mode) {
                Mode.COMMAND -> if (recording) {
                    val take = minOf(n, samples.size - length)
                    buffer.copyInto(samples, length, 0, take)
                    length += take
                }
                Mode.WAKE -> {
                    recording = false // a command that ended without a result (a call came in)
                    preRoll.addLast(buffer.copyOf(n))
                    if (preRoll.size > PRE_ROLL_BUFFERS) preRoll.removeFirst()
                }
                else -> Unit
            }
        }

        fun start() {
            length = 0
            for (b in preRoll) {
                b.copyInto(samples, length)
                length += b.size
            }
            preRoll.clear()
            preRollLength = length
            recording = true
        }

        fun finish(): Recording? {
            if (!recording) return null
            recording = false
            return Recording(samples.copyOf(length), preRollLength)
        }
    }

    private fun release(record: AudioRecord?): AudioRecord? {
        val _ = record?.runCatching { stop() } // it may never have started: released either way
        record?.release()
        return null
    }

    private fun post(block: () -> Unit) {
        main.post { if (running) block() }
    }

    private companion object {
        const val TAG = "VoiceEngine"
        const val RATE = 16_000
        const val NO_SPEECH_TIMEOUT_MS = 5_000L
        const val MAX_UTTERANCE_MS = 12_000L
        const val EARCON_SKIP_MS = 150L
        const val IDLE_SLEEP_MS = 200L
        const val MIC_RETRY_MS = 2_000L
        const val CALL_CHECK_MS = 1_000L
        const val STOP_TIMEOUT_MS = 2_000L

        /** Guesses asked of the command recognizer; the rules try them in order. */
        const val MAX_ALTERNATIVES = 3
        const val LEVEL_BUFFERS = 2
        const val PRE_ROLL_BUFFERS = 25 // 2.5 s
        const val MAX_RECORDING_S = 16 // pre-roll + MAX_UTTERANCE_MS, with room
    }
}
