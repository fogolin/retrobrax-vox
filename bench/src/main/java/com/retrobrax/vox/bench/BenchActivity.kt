// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.bench

import android.Manifest
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.retrobrax.vox.stt.AutoGain
import java.util.Locale
import kotlin.concurrent.thread
import org.json.JSONObject

/**
 * Left: whoever drives reads the phrases aloud, with the engine off, then with it and the fan on.
 * Each reading is kept apart (`p1-engine-off-1`, `-2`…): how one reading helps with the next is
 * what a voice profile will be tried on. Right: the measuring.
 */
class BenchActivity : AppCompatActivity() {
    private val main = Handler(Looper.getMainLooper())
    private val files by lazy { BenchFiles(this) }
    private val phrases by lazy {
        assets.open("phrases.txt").bufferedReader().readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.substringBefore('|') }
    }

    private val prompt by lazy { findViewById<TextView>(R.id.prompt) }
    private val hint by lazy { findViewById<TextView>(R.id.hint) }
    private val quiet by lazy { findViewById<Button>(R.id.recordQuiet) }
    private val engine by lazy { findViewById<Button>(R.id.recordEngine) }
    private val person by lazy { findViewById<Button>(R.id.person) }
    private val stop by lazy { findViewById<Button>(R.id.stop) }
    private val measure by lazy { findViewById<Button>(R.id.measure) }
    private val status by lazy { findViewById<TextView>(R.id.status) }
    private val table by lazy { findViewById<TextView>(R.id.table) }

    private var who = 1
    @Volatile private var recording = false
    private var queue: List<Step> = emptyList()
    private var connection: ServiceConnection? = null

    private var wanted: String? = null
    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        wanted?.takeIf { granted }?.let(::record)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_bench)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        quiet.setOnClickListener { askThenRecord(QUIET) }
        engine.setOnClickListener { askThenRecord(ENGINE) }
        person.setOnClickListener {
            who = who % PEOPLE + 1
            show()
        }
        stop.setOnClickListener { recording = false }
        measure.setOnClickListener { if (queue.isEmpty()) start() else cancel() }
        show()
    }

    override fun onStop() {
        super.onStop()
        recording = false
    }

    override fun onDestroy() {
        cancel()
        super.onDestroy()
    }

    // --- recording ---

    private fun askThenRecord(place: String) {
        val set = files.nextSet("p$who-$place")
        wanted = set
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            record(set)
        } else {
            askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun record(set: String) {
        if (recording) return
        recording = true
        show()
        thread(name = "vox-bench-mic") {
            val problem = try {
                Mic().use { mic -> phrases.forEachIndexed { i, phrase -> if (recording) one(mic, set, i, phrase) } }
                null
            } catch (e: IllegalStateException) {
                e.message
            }
            val finished = recording
            recording = false
            main.post {
                prompt.text = problem ?: getString(if (finished) R.string.recorded else R.string.stopped)
                hint.text = ""
                show()
            }
        }
    }

    /** Shows the phrase for a moment, then keeps what is said. */
    private fun one(mic: Mic, set: String, i: Int, phrase: String) {
        main.post {
            prompt.text = phrase
            prompt.isActivated = false
            hint.text = getString(R.string.read_it, i + 1, phrases.size)
        }
        mic.take(READ_SECONDS) { recording } ?: return
        main.post {
            prompt.isActivated = true
            hint.text = getString(R.string.say_it, i + 1, phrases.size)
        }
        val samples = mic.take(SAY_SECONDS) { recording } ?: return
        files.saveClip(set, String.format(Locale.ROOT, "%02d", i), phrase, samples)
        val db = AutoGain.dbfs(AutoGain.peak(samples, samples.size))
        main.post { status.text = getString(R.string.level, db) }
    }

    // --- measuring ---

    private fun start() {
        files.clearReports()
        queue = files.steps()
        if (queue.isNotEmpty() && files.allClips().isNotEmpty()) launch() else queue = emptyList()
        show()
    }

    private fun launch() {
        val step = queue.first()
        val intent = Intent(this, MeasureService::class.java)
            .putExtra(MeasureService.MODEL, step.model.name)
            .putExtra(MeasureService.THREADS, step.threads)
        val link = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) = Unit

            // The process ends itself after each step, or Android ended it: next either way.
            override fun onServiceDisconnected(name: ComponentName) = next(step)
        }
        connection = link
        bindService(intent, link, Context.BIND_AUTO_CREATE or Context.BIND_IMPORTANT)
        follow(step)
    }

    /** Keeps the progress on screen while [step] runs. */
    private fun follow(step: Step) {
        main.postDelayed(EVERY_MS) {
            if (queue.firstOrNull() == step) {
                show()
                follow(step)
            }
        }
    }

    private fun next(step: Step) {
        unbind()
        if (queue.firstOrNull() != step) return
        queue = queue.drop(1)
        // Until Android has let go of the process, binding again would reach the old one.
        if (queue.isNotEmpty()) main.postDelayed(PAUSE_MS) { if (queue.isNotEmpty()) launch() }
        show()
    }

    private fun cancel() {
        queue = emptyList()
        unbind()
        val manager = getSystemService(ActivityManager::class.java)
        manager.runningAppProcesses.orEmpty().filter { it.processName == packageName + MeasureService.PROCESS }
            .forEach { android.os.Process.killProcess(it.pid) }
        if (!isDestroyed) show()
    }

    private fun unbind() {
        connection?.let(::unbindService)
        connection = null
    }

    private fun show() {
        val clips = files.allClips().groupingBy { it.set }.eachCount()
        val steps = files.steps()
        quiet.isEnabled = !recording && queue.isEmpty()
        engine.isEnabled = quiet.isEnabled
        person.isEnabled = quiet.isEnabled
        person.text = getString(R.string.person, who)
        stop.visibility = if (recording) View.VISIBLE else View.INVISIBLE
        measure.isEnabled = !recording && steps.isNotEmpty() && clips.isNotEmpty()
        measure.setText(if (queue.isEmpty()) R.string.measure else R.string.cancel)
        val done = steps.size - queue.size
        status.text = when {
            queue.isNotEmpty() -> getString(R.string.running, queue.first().name, done + 1, steps.size)
            steps.isEmpty() -> getString(R.string.no_models)
            else -> getString(R.string.clips, clips.entries.joinToString { "${it.key} ${it.value}" }.ifEmpty { "0" })
        }
        table.text = steps.mapNotNull { step -> files.report(step)?.let { row(step, it) } }.joinToString("\n")
    }

    private fun row(step: Step, report: JSONObject): String {
        report.optString("error").takeIf { it.isNotEmpty() }?.let { return "${step.name}: $it" }
        val clips = report.getJSONArray("clips").let { all -> List(all.length()) { all.getJSONObject(it) } }
        if (!report.optBoolean("done")) {
            return getString(if (step in queue) R.string.row_going else R.string.row_failed, step.name, clips.size, report.getInt("of"))
        }
        val right = clips.count { it.getString("verdict") == Verdict.RIGHT.name }
        val waits = clips.map { it.getDouble("afterMs") }.sorted()
        val busy = clips.sumOf { it.getDouble("duringMs") } / 10 / clips.sumOf { it.getDouble("seconds") }
        return getString(
            R.string.row, step.model.name, step.threads, right, clips.size,
            waits[waits.size / 2] / 1000, waits.last() / 1000, busy, report.getLong("peakMb"), report.getLong("loadMs") / 1000.0,
        )
    }

    private inline fun Handler.postDelayed(ms: Long, crossinline work: () -> Unit) = postDelayed({ work() }, ms)

    private companion object {
        const val PEOPLE = 4
        const val QUIET = "engine-off"
        const val ENGINE = "engine-on"
        const val READ_SECONDS = 1.5
        const val SAY_SECONDS = 4.0
        const val PAUSE_MS = 1500L
        const val EVERY_MS = 1000L
    }
}
