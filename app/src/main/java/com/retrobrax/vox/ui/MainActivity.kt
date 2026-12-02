// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.retrobrax.vox.BuildConfig
import com.retrobrax.vox.R
import com.retrobrax.vox.Settings
import com.retrobrax.vox.lang.Languages
import com.retrobrax.vox.service.AssistantState
import com.retrobrax.vox.service.AssistantState.Phase
import com.retrobrax.vox.service.AssistantState.Problem
import com.retrobrax.vox.service.VoiceService
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Settings and status. Talking happens through the service, with or without this screen. */
class MainActivity : AppCompatActivity() {

    private lateinit var settings: Settings
    private lateinit var languageGroup: RadioGroup

    private val askPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted[Manifest.permission.RECORD_AUDIO] == true) VoiceService.start(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        settings = Settings(this)

        val status = findViewById<TextView>(R.id.status)
        val lastHeard = findViewById<TextView>(R.id.lastHeard)
        val startStop = findViewById<Button>(R.id.startStop)
        val wakeEnabled = findViewById<CheckBox>(R.id.wakeEnabled)
        val navApp = findViewById<RadioGroup>(R.id.navApp)
        val home = findViewById<EditText>(R.id.home)
        val work = findViewById<EditText>(R.id.work)
        val startOnBoot = findViewById<CheckBox>(R.id.startOnBoot)
        val speakReplies = findViewById<CheckBox>(R.id.speakReplies)
        val backgroundPermission = findViewById<Button>(R.id.backgroundPermission)
        val micLevel = findViewById<ProgressBar>(R.id.micLevel)
        val micLevelText = findViewById<TextView>(R.id.micLevelText)
        val micSource = findViewById<RadioGroup>(R.id.micSource)
        val autoGain = findViewById<CheckBox>(R.id.autoGain)
        val captureAudio = findViewById<CheckBox>(R.id.captureAudio)
        languageGroup = findViewById(R.id.language)

        // One button per language pack, so a new language needs no layout change.
        Languages.all.forEach { pack ->
            languageGroup.addView(RadioButton(this).apply { id = View.generateViewId(); tag = pack.id; text = pack.displayName })
        }
        languageGroup.check(languageGroup.findViewWithTag<View>(settings.languageId)?.id ?: languageGroup.getChildAt(0).id)

        wakeEnabled.isChecked = settings.wakeWordEnabled
        navApp.check(if (settings.navigationApp == Settings.NAV_MAPS) R.id.navMaps else R.id.navWaze)
        home.setText(settings.homeAddress)
        work.setText(settings.workAddress)
        startOnBoot.isChecked = settings.startOnBoot
        speakReplies.isChecked = settings.speakReplies
        micSource.check(
            when (settings.micSource) {
                Settings.MIC_DEFAULT -> R.id.micSourceDefault
                Settings.MIC_CALL -> R.id.micSourceCall
                else -> R.id.micSourceRecognition
            },
        )
        autoGain.isChecked = settings.autoGain
        captureAudio.isChecked = settings.captureAudio
        findViewById<TextView>(R.id.version).text = getString(R.string.version, BuildConfig.VERSION_NAME)

        findViewById<Button>(R.id.talkNow).setOnClickListener { VoiceService.start(this, VoiceService.ACTION_LISTEN_NOW) }
        backgroundPermission.setOnClickListener { openBackgroundPermission() }
        startStop.setOnClickListener {
            if (AssistantState.state.value.phase == Phase.STOPPED || AssistantState.state.value.phase == Phase.ERROR) {
                ensurePermissionsAndStart()
            } else {
                VoiceService.stop(this)
            }
        }
        findViewById<Button>(R.id.save).setOnClickListener {
            settings.languageId = languageGroup.findViewById<View>(languageGroup.checkedRadioButtonId)?.tag as? String
                ?: settings.languageId
            settings.wakeWordEnabled = wakeEnabled.isChecked
            settings.navigationApp = if (navApp.checkedRadioButtonId == R.id.navMaps) Settings.NAV_MAPS else Settings.NAV_WAZE
            settings.homeAddress = home.text.toString()
            settings.workAddress = work.text.toString()
            settings.startOnBoot = startOnBoot.isChecked
            settings.speakReplies = speakReplies.isChecked
            settings.micSource = when (micSource.checkedRadioButtonId) {
                R.id.micSourceDefault -> Settings.MIC_DEFAULT
                R.id.micSourceCall -> Settings.MIC_CALL
                else -> Settings.MIC_VOICE_RECOGNITION
            }
            settings.autoGain = autoGain.isChecked
            settings.captureAudio = captureAudio.isChecked
            VoiceService.start(this, VoiceService.ACTION_RESTART)
            Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                AssistantState.state.collect { s ->
                    status.text = statusText(s)
                    lastHeard.text = if (s.lastHeard.isEmpty()) "" else getString(R.string.last_heard, s.lastHeard, s.lastCommand)
                    val running = s.phase != Phase.STOPPED && s.phase != Phase.ERROR
                    startStop.setText(if (running) R.string.stop else R.string.start)
                    val db = if (running) s.micPeakDb else MIN_DB
                    micLevel.progress = (db - MIN_DB).roundToInt().coerceIn(0, -MIN_DB.toInt())
                    micLevelText.text = getString(R.string.mic_level, db.roundToInt(), (20 * log10(s.micGain)).roundToInt())
                }
            }
        }

        ensurePermissionsAndStart()
    }

    override fun onStart() {
        super.onStart()
        AssistantState.uiVisible = true
        findViewById<Button>(R.id.backgroundPermission).visibility =
            if (AndroidSettings.canDrawOverlays(this)) View.GONE else View.VISIBLE
    }

    override fun onStop() {
        AssistantState.uiVisible = false
        super.onStop()
    }

    private fun statusText(s: AssistantState.State): String {
        val main = when (s.phase) {
            Phase.STOPPED -> getString(R.string.status_stopped)
            Phase.LOADING -> getString(R.string.status_loading)
            Phase.WAITING_FOR_WAKE_WORD -> getString(R.string.status_waiting_phrase, settings.language.wakePhrases.first())
            Phase.IDLE -> getString(R.string.status_idle)
            Phase.LISTENING -> getString(R.string.status_listening)
            Phase.PAUSED -> getString(R.string.status_paused)
            Phase.ERROR -> getString(R.string.status_error)
        }
        val problem = when (s.problem) {
            Problem.NO_MIC_PERMISSION -> getString(R.string.problem_mic_permission)
            Problem.MODEL_MISSING -> getString(R.string.problem_model_missing, settings.language.id)
            Problem.MIC_BUSY -> getString(R.string.problem_mic_busy)
            Problem.UNEXPECTED -> getString(R.string.problem_unexpected)
            null -> null
        }
        val voice = if (s.voiceMissing) getString(R.string.problem_no_voice) else null
        return listOfNotNull(main, problem, voice).joinToString("\n")
    }

    /** Some head-unit ROMs strip this settings screen; fall back to the app's details page. */
    private fun openBackgroundPermission() {
        val uri = "package:$packageName".toUri()
        try {
            startActivity(Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION, uri))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No overlay permission screen", e)
            try {
                startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
            } catch (e2: ActivityNotFoundException) {
                Log.w(TAG, "No app details screen either", e2)
                Toast.makeText(this, R.string.no_permission_screen, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun ensurePermissionsAndStart() {
        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }

        if (needed.isEmpty()) VoiceService.start(this) else askPermissions.launch(needed.toTypedArray())
    }

    private companion object {
        const val TAG = "MainActivity"

        /** The level bar's left end, in dBFS (the bar spans MIN_DB..0). */
        const val MIN_DB = -60f
    }
}
