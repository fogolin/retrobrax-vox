// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.bench

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.retrobrax.vox.stt.AutoGain
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

/**
 * Runs one recognizer over every clip, saves what it found, and ends its own process. The screen
 * binds to it, so it works with the priority Vox has in use, not a background app's (which Android
 * keeps on the slow cores).
 */
class MeasureService : Service() {
    private var worker: Thread? = null

    override fun onBind(intent: Intent): IBinder {
        val files = BenchFiles(this)
        val step = Step(File(files.models, requireNotNull(intent.getStringExtra(MODEL))), intent.getIntExtra(THREADS, 2))
        if (worker == null) worker = thread(name = "vox-measure") { run(files, step) }
        return Binder()
    }

    private fun run(files: BenchFiles, step: Step) {
        val report = JSONObject()
            .put("model", step.model.name).put("threads", step.threads)
            .put("startedMs", System.currentTimeMillis())
            .put("cpuset", read("/proc/self/cpuset"))
            .put("memAvailableMb", memory("/proc/meminfo", "MemAvailable"))
            .put("heatBefore", heat())
            .put("clips", JSONArray()).put("of", 0)
        files.save(step.name, report) // Loading can be what the memory isn't enough for.
        try {
            var from = SystemClock.elapsedRealtime()
            val engine = Engines.load(step.model, step.threads)
            report.put("loadMs", SystemClock.elapsedRealtime() - from)
            // Four threads write what two do: a few clips are enough for the time.
            val clips = files.allClips().let { if (step.threads > 2) it.take(QUICK_CLIPS) else it }
            // The first run warms the caches; not counted.
            clips.firstOrNull()?.let { engine.hear(it.samples()) }
            from = SystemClock.elapsedRealtime()
            val cpu = Process.getElapsedCpuTime()
            val heard = JSONArray()
            report.put("clips", heard).put("of", clips.size)
            for (clip in clips) {
                if (SystemClock.elapsedRealtime() - from > LIMIT_MS) break
                heard.put(hear(engine, clip))
                files.save(step.name, report) // The screen's progress, and what is left if Android ends us.
            }
            report.put("cpuMs", Process.getElapsedCpuTime() - cpu)
                .put("wallMs", SystemClock.elapsedRealtime() - from)
        } catch (e: Exception) {
            Log.w(TAG, "${step.name} failed", e)
            report.put("error", e.message ?: e.javaClass.simpleName)
        }
        report.put("done", true).put("peakMb", memory("/proc/self/status", "VmHWM")).put("heatAfter", heat())
        files.save(step.name, report)
        Log.i(TAG, "${step.name} done")
        Process.killProcess(Process.myPid())
    }

    private fun hear(engine: Engine, clip: Clip): JSONObject {
        val samples = clip.samples()
        val peakDb = AutoGain.dbfs(AutoGain.peak(samples, samples.size))
        val heard = engine.hear(raised(samples))
        return JSONObject()
            .put("set", clip.set).put("id", clip.id).put("want", clip.want)
            .put("seconds", samples.size / RATE).put("peakDb", peakDb.toDouble())
            .put("heard", JSONArray(heard.guesses))
            .put("verdict", Judge.judge(clip.want, heard.guesses).name)
            .put("duringMs", heard.duringMs).put("afterMs", heard.afterMs)
    }

    /** The gain Vox applies before its recognizers, 100 ms at a time. */
    private fun raised(samples: ShortArray): ShortArray {
        val gain = AutoGain()
        val out = ShortArray(samples.size)
        val buffer = ShortArray(RATE.toInt() / 10)
        for (from in samples.indices step buffer.size) {
            val n = minOf(buffer.size, samples.size - from)
            samples.copyInto(buffer, 0, from, from + n)
            gain.process(buffer, n)
            buffer.copyInto(out, from, 0, n)
        }
        return out
    }

    private fun read(path: String): String = try {
        File(path).readText().trim()
    } catch (e: IOException) {
        e.message.orEmpty()
    }

    /** A "Name:   1234 kB" line, in MB; -1 when it isn't there. */
    private fun memory(path: String, name: String): Long =
        read(path).lineSequence().firstOrNull { it.startsWith("$name:") }?.filter(Char::isDigit)?.toLongOrNull()?.div(1024) ?: -1

    /** The kernel's thermal zones, in degrees; empty when Android doesn't let an app read them. */
    private fun heat(): JSONObject {
        val zones = JSONObject()
        File("/sys/class/thermal").listFiles { f -> f.name.startsWith("thermal_zone") }.orEmpty().sortedBy { it.name }.forEach { zone ->
            read("$zone/temp").toDoubleOrNull()?.let { zones.put("${zone.name} ${read("$zone/type")}", if (it > 1000) it / 1000 else it) }
        }
        return zones
    }

    companion object {
        const val MODEL = "model"
        const val THREADS = "threads"

        /** As in the manifest. */
        const val PROCESS = ":measure"
        private const val TAG = "vox-bench"
        private const val RATE = 16_000.0
        private const val QUICK_CLIPS = 12

        /** A slow recognizer hears fewer clips instead of holding up the visit. */
        private const val LIMIT_MS = 240_000L
    }
}
