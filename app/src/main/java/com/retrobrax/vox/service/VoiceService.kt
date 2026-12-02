// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.retrobrax.vox.R
import com.retrobrax.vox.Settings
import com.retrobrax.vox.actions.ActionExecutor
import com.retrobrax.vox.lang.LanguagePack
import com.retrobrax.vox.nlu.Assistant
import com.retrobrax.vox.nlu.CommandParser
import com.retrobrax.vox.nlu.WakeWord
import com.retrobrax.vox.service.AssistantState.Phase
import com.retrobrax.vox.service.AssistantState.Problem
import com.retrobrax.vox.stt.ModelStore
import com.retrobrax.vox.stt.VoiceEngine
import com.retrobrax.vox.stt.VoiceEngine.Mode
import com.retrobrax.vox.tts.Speaker
import com.retrobrax.vox.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.vosk.Model

/**
 * Foreground service that owns the microphone: loads the language's model,
 * waits for "Hey Vox" (or the talk button), runs one turn, speaks the reply.
 */
class VoiceService : LifecycleService(), VoiceEngine.Listener {

    private lateinit var settings: Settings
    private var language: LanguagePack? = null
    private var model: Model? = null
    private var engine: VoiceEngine? = null
    private var speaker: Speaker? = null
    private var assistant: Assistant? = null
    private var loading: Job? = null
    private var listenWhenReady = false
    private var focus: AudioFocusRequest? = null
    private val beep by lazy { runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, BEEP_VOLUME) }.getOrNull() }

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (!goForeground()) return START_NOT_STICKY

        when (intent?.action ?: ACTION_START) {
            ACTION_STOP -> {
                shutdown()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RESTART -> {
                shutdown()
                boot()
            }
            ACTION_LISTEN_NOW -> if (engine != null) listenNow() else {
                listenWhenReady = true
                boot()
            }
            else -> boot()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        shutdown()
        beep?.release()
        super.onDestroy()
    }

    // --- Lifecycle ------------------------------------------------------------

    /** Loads the model and starts listening; no-op when already up or loading. */
    private fun boot() {
        if (engine != null || loading?.isActive == true) return
        val pack = settings.language
        language = pack
        publish(Phase.LOADING)
        loading = lifecycleScope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) { Model(ModelStore(this@VoiceService).resolve(pack.id).absolutePath) }
                model = loaded
                speaker = Speaker(this@VoiceService, pack.locale) { ok ->
                    AssistantState.update { it.copy(voiceMissing = !ok) }
                }
                assistant = Assistant(CommandParser(listOf(pack)), ActionExecutor(this@VoiceService, settings, pack), pack.id)
                engine = VoiceEngine(this@VoiceService, loaded, WakeWord(pack.wakePhrases), this@VoiceService)
                    .also { it.start(restingMode()) }
                publish(restingPhase())
                if (listenWhenReady) listenNow()
            } catch (e: ModelStore.ModelMissingException) {
                Log.e(TAG, "Model missing", e)
                fail(Problem.MODEL_MISSING)
            } catch (e: java.io.IOException) {
                Log.e(TAG, "Model failed to load", e)
                fail(Problem.MODEL_MISSING)
            }
        }
    }

    private fun shutdown() {
        loading?.cancel()
        loading = null
        listenWhenReady = false
        engine?.stop()
        engine = null
        model?.close()
        model = null
        speaker?.shutdown()
        speaker = null
        assistant = null
        releaseFocus()
        publish(Phase.STOPPED)
    }

    private fun fail(problem: Problem) {
        shutdown()
        AssistantState.update { it.copy(phase = Phase.ERROR, problem = problem) }
        updateNotification()
    }

    private fun restingMode() = if (settings.wakeWordEnabled) Mode.WAKE else Mode.IDLE
    private fun restingPhase() = if (settings.wakeWordEnabled) Phase.WAITING_FOR_WAKE_WORD else Phase.IDLE

    // --- One turn ---------------------------------------------------------------

    private fun listenNow() {
        listenWhenReady = false
        val engine = engine ?: return
        beep?.startTone(ToneGenerator.TONE_PROP_BEEP, BEEP_MS)
        requestFocus()
        engine.setMode(Mode.COMMAND)
        publish(Phase.LISTENING)
    }

    override fun onWake() {
        // The engine already switched to COMMAND; this is the user-facing part.
        beep?.startTone(ToneGenerator.TONE_PROP_BEEP, BEEP_MS)
        requestFocus()
        publish(Phase.LISTENING)
    }

    override fun onPartial(text: String) {
        AssistantState.update { it.copy(lastHeard = text) }
    }

    override fun onCommand(text: String) {
        val assistant = assistant ?: return
        if (text.isBlank()) {
            endTurn()
            return
        }
        lifecycleScope.launch {
            val turn = assistant.handle(text)
            Log.i(TAG, "Heard \"${turn.heard}\" → ${turn.command}")
            AssistantState.update { it.copy(lastHeard = turn.heard, lastCommand = turn.command.toString()) }
            val reply = turn.reply
            val speaker = speaker
            if (reply != null && settings.speakReplies && speaker != null) speaker.speak(reply) { endTurn() } else endTurn()
        }
    }

    private fun endTurn() {
        releaseFocus()
        engine?.setMode(restingMode())
        publish(restingPhase())
    }

    override fun onMicUnavailable(inCall: Boolean) {
        if (inCall) publish(Phase.PAUSED) else AssistantState.update { it.copy(problem = Problem.MIC_BUSY) }
    }

    override fun onMicBack() {
        AssistantState.update { it.copy(problem = null) }
        publish(restingPhase())
    }

    override fun onFailure(error: Throwable) {
        fail(if (error is SecurityException) Problem.NO_MIC_PERMISSION else Problem.UNEXPECTED)
    }

    // --- Audio focus: music ducks while we listen and talk --------------------

    private fun requestFocus() {
        if (focus != null) return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .build()
        getSystemService(AudioManager::class.java).requestAudioFocus(request)
        focus = request
    }

    private fun releaseFocus() {
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
    }

    // --- Notification -------------------------------------------------------

    private fun publish(phase: Phase) {
        AssistantState.update { it.copy(phase = phase, problem = if (phase == Phase.ERROR) it.problem else null) }
        updateNotification()
    }

    /** Must run within seconds of every startForegroundService(); false when Android refuses. */
    private fun goForeground(): Boolean = try {
        // The microphone type exists from Android 11; Android 10 rejects types it doesn't know.
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
        true
    } catch (e: RuntimeException) {
        // Android 14+ refuses a microphone service started from the background (e.g. at boot).
        Log.e(TAG, "Cannot start in the foreground", e)
        AssistantState.update { it.copy(phase = Phase.ERROR, problem = Problem.UNEXPECTED) }
        stopSelf()
        false
    }

    private fun updateNotification() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        ) {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification())
        }
    }

    private fun notification(): Notification {
        val state = AssistantState.state.value
        val text = getString(
            when (state.phase) {
                Phase.LOADING -> R.string.status_loading
                Phase.WAITING_FOR_WAKE_WORD -> R.string.status_waiting
                Phase.IDLE -> R.string.status_idle
                Phase.LISTENING -> R.string.status_listening
                Phase.PAUSED -> R.string.status_paused
                Phase.ERROR -> R.string.status_error
                Phase.STOPPED -> R.string.status_stopped
            },
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val talk = PendingIntent.getService(
            this, 1, Intent(this, VoiceService::class.java).setAction(ACTION_LISTEN_NOW), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(open)
            .addAction(0, getString(R.string.talk_now), talk)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()
    }

    private fun createChannel() {
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_START = "com.retrobrax.vox.action.START"
        const val ACTION_LISTEN_NOW = "com.retrobrax.vox.action.LISTEN_NOW"
        const val ACTION_RESTART = "com.retrobrax.vox.action.RESTART"
        const val ACTION_STOP = "com.retrobrax.vox.action.STOP"

        private const val TAG = "VoiceService"
        private const val CHANNEL_ID = "assistant"
        private const val NOTIFICATION_ID = 1
        private const val BEEP_VOLUME = 60
        private const val BEEP_MS = 120

        /** Starts (or pokes) the service. Without the mic permission it records the problem instead. */
        fun start(context: Context, action: String = ACTION_START) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                AssistantState.update { it.copy(phase = Phase.ERROR, problem = Problem.NO_MIC_PERMISSION) }
                return
            }
            ContextCompat.startForegroundService(context, Intent(context, VoiceService::class.java).setAction(action))
        }

        /** Stops the service if it runs. Call from the foreground (the settings screen). */
        fun stop(context: Context) {
            context.startService(Intent(context, VoiceService::class.java).setAction(ACTION_STOP))
        }
    }
}
