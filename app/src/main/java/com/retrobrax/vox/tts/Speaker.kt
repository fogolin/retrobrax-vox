// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.tts

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/** Spoken replies through the system text-to-speech engine. Call from the main thread. */
class Speaker(context: Context, private val locale: Locale, onReady: (voiceAvailable: Boolean) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val pending = mutableMapOf<String, () -> Unit>()
    private val ids = AtomicInteger()
    private var ready = false

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        main.post {
            ready = status == TextToSpeech.SUCCESS && setUp()
            onReady(ready)
        }
    }

    private fun setUp(): Boolean {
        val result = tts.setLanguage(locale)
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) = Unit
            override fun onDone(utteranceId: String) = finished(utteranceId)

            @Deprecated("Required override on older APIs")
            override fun onError(utteranceId: String) = finished(utteranceId)
            override fun onError(utteranceId: String, errorCode: Int) = finished(utteranceId)
        })
        val ok = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
        if (!ok) Log.w(TAG, "No text-to-speech voice for $locale (result $result)")
        return ok
    }

    /** Speaks [text], then runs [onDone] on the main thread (right away if speech isn't available). */
    fun speak(text: String, onDone: () -> Unit) {
        if (!ready) {
            onDone()
            return
        }
        val id = "vox-${ids.incrementAndGet()}"
        pending[id] = onDone
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) finished(id)
    }

    private fun finished(id: String) {
        main.post { pending.remove(id)?.invoke() }
    }

    fun shutdown() {
        pending.clear()
        tts.stop()
        tts.shutdown()
    }

    private companion object {
        const val TAG = "Speaker"
    }
}
