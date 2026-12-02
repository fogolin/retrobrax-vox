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
 * - IDLE: mic released (push-to-talk only, or during a phone call).
 *
 * Callbacks arrive on the main thread.
 */
class VoiceEngine(
    context: Context,
    private val model: Model,
    private val wakeWord: WakeWord,
    private val listener: Listener,
) {
    enum class Mode { IDLE, WAKE, COMMAND, MUTED }

    interface Listener {
        fun onWake()

        /** One utterance's text; empty when nothing was said before the timeout. */
        fun onCommand(text: String)
        fun onPartial(text: String)
        fun onMicUnavailable(inCall: Boolean)
        fun onMicBack()
        fun onFailure(error: Throwable)
    }

    private val appContext = context.applicationContext
    private val audio = appContext.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val requested = AtomicReference(Mode.IDLE)

    @Volatile private var running = false
    private var worker: Thread? = null

    fun start(mode: Mode) {
        check(!running) { "already started" }
        requested.set(mode)
        running = true
        worker = thread(name = "vox-audio") { loop() }
    }

    fun setMode(mode: Mode) = requested.set(mode)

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
                    val buffer = ShortArray(RATE / 10)
                    var current = Mode.IDLE
                    var commandStart = 0L
                    var heardSpeech = false
                    var inCall = false
                    var callCheck = 0L
                    var micDown = false

                    while (running) {
                        val now = SystemClock.elapsedRealtime()
                        if (now >= callCheck) {
                            val call = audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION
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
                                val text = when {
                                    final -> VoskJson.text(command.result)
                                    elapsed > MAX_UTTERANCE_MS -> VoskJson.text(command.finalResult)
                                    else -> null
                                }
                                if (text == null) {
                                    val partial = VoskJson.text(command.partialResult)
                                    if (partial.isNotEmpty()) {
                                        heardSpeech = true
                                        post { listener.onPartial(partial) }
                                    } else if (!heardSpeech && elapsed > NO_SPEECH_TIMEOUT_MS) {
                                        deliver("")
                                    }
                                } else if (text.isNotEmpty() || heardSpeech || elapsed > NO_SPEECH_TIMEOUT_MS) {
                                    deliver(text)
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

    private fun deliver(text: String) {
        if (requested.compareAndSet(Mode.COMMAND, Mode.MUTED)) post { listener.onCommand(text) }
    }

    private fun openMic(): AudioRecord? {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException("RECORD_AUDIO not granted")
        }
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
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

    private fun release(record: AudioRecord?): AudioRecord? {
        record?.runCatching { stop() }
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
    }
}
