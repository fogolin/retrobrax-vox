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
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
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
        settings = Settings(this)
        setTheme(Looks.byId(settings.look).theme)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        if (resources.getBoolean(R.bool.has_rail)) hideStatusBar()

        val status = findViewById<TextView>(R.id.status)
        val problem = findViewById<TextView>(R.id.problem)
        val voiceProblem = findViewById<View>(R.id.voiceProblem)
        val languageCode = findViewById<TextView>(R.id.languageCode)
        val lastHeard = findViewById<TextView>(R.id.lastHeard)
        val lastCommand = findViewById<TextView>(R.id.lastCommand)
        val wave = findViewById<WaveView>(R.id.wave)
        val talkNow = findViewById<Button>(R.id.talkNow)
        val startStop = findViewById<Button>(R.id.startStop)
        val wakeEnabled = findViewById<CompoundButton>(R.id.wakeEnabled)
        val navApp = findViewById<RadioGroup>(R.id.navApp)
        val home = findViewById<EditText>(R.id.home)
        val work = findViewById<EditText>(R.id.work)
        val startOnBoot = findViewById<CompoundButton>(R.id.startOnBoot)
        val speakReplies = findViewById<CompoundButton>(R.id.speakReplies)
        val micLevel = findViewById<ProgressBar>(R.id.micLevel)
        val micLevelText = findViewById<TextView>(R.id.micLevelText)
        val micSource = findViewById<RadioGroup>(R.id.micSource)
        val autoGain = findViewById<CompoundButton>(R.id.autoGain)
        val captureAudio = findViewById<CompoundButton>(R.id.captureAudio)
        languageGroup = findViewById(R.id.language)

        // One button per language pack, so a new language needs no layout change.
        Languages.all.forEach { pack ->
            languageGroup.addChip(pack.id, pack.displayName)
        }
        // A language chosen and not saved yet stays chosen when the screen is made again.
        val language = savedInstanceState?.getString(CHOSEN_LANGUAGE) ?: settings.languageId
        languageGroup.check(languageGroup.findViewWithTag<View>(language)?.id ?: languageGroup.getChildAt(0).id)
        showLooks()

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
        micLevel.progressDrawable = SegmentsDrawable(this)
        autoGain.isChecked = settings.autoGain
        captureAudio.isChecked = settings.captureAudio
        findViewById<TextView>(R.id.version).text = getString(R.string.version, BuildConfig.VERSION_NAME)

        talkNow.setOnClickListener { VoiceService.start(this, VoiceService.ACTION_LISTEN_NOW) }
        findViewById<Button>(R.id.allowBackground).setOnClickListener { openBackgroundPermission() }
        startStop.setOnClickListener {
            if (AssistantState.state.value.phase == Phase.STOPPED || AssistantState.state.value.phase == Phase.ERROR) {
                ensurePermissionsAndStart()
            } else {
                VoiceService.stop(this)
            }
        }
        findViewById<Button>(R.id.save).setOnClickListener {
            settings.languageId = chosenLanguage() ?: settings.languageId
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
                    val lamp = Lamp.of(s).drawable
                    status.setCompoundDrawablesRelativeWithIntrinsicBounds(lamp, 0, 0, 0)
                    problem.setCompoundDrawablesRelativeWithIntrinsicBounds(lamp, 0, 0, 0)
                    problem.text = problemText(s)
                    problem.isVisible = s.problem != null
                    voiceProblem.isVisible = s.voiceMissing
                    languageCode.text = settings.language.id
                    lastHeard.text = if (s.lastHeard.isEmpty()) "" else getString(R.string.heard, s.lastHeard).uppercase()
                    lastCommand.text = if (s.lastCommand.isEmpty()) "" else getString(R.string.last_command, s.lastCommand).uppercase()
                    val running = s.phase != Phase.STOPPED && s.phase != Phase.ERROR
                    startStop.setText(if (running) R.string.stop else R.string.start)
                    val db = if (running) s.micPeakDb else MIN_DB
                    micLevel.progress = (db - MIN_DB).roundToInt().coerceIn(0, -MIN_DB.toInt())
                    talkNow.isActivated = s.phase == Phase.LISTENING
                    wave.show(s.phase == Phase.LISTENING, ((db - MIN_DB) / -MIN_DB).coerceIn(0f, 1f))
                    micLevelText.text = getString(R.string.mic_level, db.roundToInt(), (20 * log10(s.micGain)).roundToInt())
                }
            }
        }

        ensurePermissionsAndStart()
    }

    override fun onStart() {
        super.onStart()
        AssistantState.uiVisible = true
        findViewById<View>(R.id.backgroundPermission).isVisible = !AndroidSettings.canDrawOverlays(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(CHOSEN_LANGUAGE, chosenLanguage())
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        AssistantState.uiVisible = false
        super.onStop()
    }

    private fun statusText(s: AssistantState.State): String = when (s.phase) {
        Phase.STOPPED -> getString(R.string.status_stopped)
        Phase.LOADING -> getString(R.string.status_loading)
        Phase.WAITING_FOR_WAKE_WORD -> getString(R.string.status_waiting_phrase, settings.language.wakePhrases.first())
        Phase.IDLE -> getString(R.string.status_idle)
        Phase.LISTENING -> getString(R.string.status_listening)
        Phase.PAUSED -> getString(R.string.status_paused)
        Phase.ERROR -> getString(R.string.status_error)
    }

    private fun problemText(s: AssistantState.State): String = when (s.problem) {
        Problem.NO_MIC_PERMISSION -> getString(R.string.problem_mic_permission)
        Problem.MODEL_MISSING -> getString(R.string.problem_model_missing, settings.language.id)
        Problem.MIC_BUSY -> getString(R.string.problem_mic_busy)
        Problem.UNEXPECTED -> getString(R.string.problem_unexpected)
        null -> ""
    }

    /** The looks to choose from, drawn at once: the screen starts again in the new one. No section when there is only one. */
    private fun showLooks() {
        val group = findViewById<RadioGroup>(R.id.look)
        findViewById<View>(R.id.lookSection).isVisible = Looks.all.size > 1
        val used = Looks.byId(settings.look).id
        Looks.all.forEach { look -> group.addChip(look.id, getString(look.label)) }
        group.check(group.findViewWithTag<View>(used).id)
        group.setOnCheckedChangeListener { _, checked ->
            val look = group.findViewById<View>(checked)?.tag as? String
            if (look != null && look != used) {
                settings.look = look
                recreate()
            }
        }
    }

    private fun RadioGroup.addChip(tag: String, label: String) {
        val chip = layoutInflater.inflate(R.layout.chip, this, false) as Chip
        chip.id = View.generateViewId()
        chip.tag = tag
        chip.text = label
        // Made again on each start: which one is on comes from the settings, not from Android's saved state.
        chip.isSaveEnabled = false
        addView(chip)
    }

    private fun chosenLanguage(): String? = languageGroup.findViewById<View>(languageGroup.checkedRadioButtonId)?.tag as? String

    /** The unit's status bar takes a tenth of its screen; a swipe from the top brings it back. */
    private fun hideStatusBar() = WindowCompat.getInsetsController(window, window.decorView).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.statusBars())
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
        const val CHOSEN_LANGUAGE = "chosen_language"

        /** The level bar's left end, in dBFS (the bar spans MIN_DB..0). */
        const val MIN_DB = -60f
    }
}
