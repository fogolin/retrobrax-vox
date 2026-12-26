// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.actions

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings as AndroidSettings
import android.util.Log
import android.view.KeyEvent
import androidx.core.net.toUri
import com.retrobrax.vox.Settings
import com.retrobrax.vox.lang.LanguagePack
import com.retrobrax.vox.nlu.AppMatcher
import com.retrobrax.vox.nlu.Command
import com.retrobrax.vox.nlu.CommandExecutor
import com.retrobrax.vox.nlu.MusicApp
import com.retrobrax.vox.nlu.MusicMatcher
import com.retrobrax.vox.nlu.SavedPlace
import com.retrobrax.vox.service.AssistantState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Turns a [Command] into Android actions. Returns what to say back (null = say nothing).
 * Every app it looks for is declared under <queries> in the manifest; without that,
 * Android 11+ hides other apps from us.
 */
class ActionExecutor(
    private val context: Context,
    private val settings: Settings,
    private val language: LanguagePack,
    private val callHandler: CallHandler = UnsupportedCallHandler,
) : CommandExecutor {
    private val phrases = language.phrases
    private val audio = context.getSystemService(AudioManager::class.java)
    private val pm = context.packageManager
    private val main = Handler(Looper.getMainLooper())

    /** The QF firmware's MCU volume (docs/FINDINGS.md); null on other units. */
    private val mcu by lazy { QfHeadUnit.mcuVolume(context) }

    override suspend fun execute(command: Command): String? = try {
        when (command) {
            is Command.Navigate -> navigate(command.destination)
            is Command.NavigateSaved -> navigateSaved(command.place)

            Command.Play -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            Command.Pause -> mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
            Command.Next -> mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            Command.Previous -> mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            is Command.PlaySearch -> if (command.on == null) playSong(command.query) else playOn(command.on, command.query)

            Command.VolumeUp -> adjustVolume(AudioManager.ADJUST_RAISE)
            Command.VolumeDown -> adjustVolume(AudioManager.ADJUST_LOWER)
            Command.Mute -> adjustVolume(AudioManager.ADJUST_MUTE)
            is Command.VolumeSet -> setVolume(command.percent)

            is Command.OpenApp -> openApp(command.name)
            is Command.Radio -> radio(command.tenthsMhz)
            is Command.Call -> if (callHandler.call(command.contact)) null else phrases.callsNotReady()

            Command.Cancel -> phrases.cancelled()
            is Command.Unknown -> phrases.didNotUnderstand()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Failed to execute $command", e)
        phrases.error()
    }

    // --- Navigation ---------------------------------------------------------

    private fun navigateSaved(place: SavedPlace): String {
        val address = if (place == SavedPlace.HOME) settings.homeAddress else settings.workAddress
        if (address.isBlank()) return phrases.noSavedPlace(place)
        val intent = navigateIntent(address) ?: return phrases.noNavApp()
        return start(intent) ?: phrases.navigatingToSaved(place)
    }

    private fun navigate(destination: String): String {
        val intent = navigateIntent(destination) ?: return phrases.noNavApp()
        return start(intent) ?: phrases.navigatingTo(destination)
    }

    private fun navigateIntent(destination: String): Intent? {
        val q = Uri.encode(destination)
        val waze = Intent(Intent.ACTION_VIEW, "https://waze.com/ul?q=$q&navigate=yes".toUri()).setPackage(WAZE)
        val maps = Intent(Intent.ACTION_VIEW, "google.navigation:q=$q".toUri()).setPackage(MAPS)
        val generic = Intent(Intent.ACTION_VIEW, "geo:0,0?q=$q".toUri())
        val order = when (settings.navigationApp) {
            Settings.NAV_MAPS -> listOf(maps, waze, generic)
            else -> listOf(waze, maps, generic)
        }
        return order.firstOrNull { it.resolveActivity(pm) != null }
    }

    // --- Media --------------------------------------------------------------

    private fun mediaKey(code: Int): String? {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return null
    }

    /** From the unit's own library when it has one we can read; else from a music app that takes a search. */
    private suspend fun playSong(query: String): String {
        val library = withContext(Dispatchers.IO) { QfHeadUnit.library(context) }
        if (library == null) return playFromSearch(query)
        val track = withContext(Dispatchers.Default) { MusicMatcher.best(query, library) }
        if (track == null) {
            Log.i(TAG, "No song for \"$query\" among ${library.size}")
            return phrases.notInLibrary(query)
        }
        val intent = QfHeadUnit.playIntent(track.path)
        if (intent.resolveActivity(pm) == null) return phrases.noMusicApp()
        return start(intent) ?: phrases.playing(track.spoken)
    }

    private fun playFromSearch(query: String): String {
        val intent = searchIntent(query)
        if (isEnabled(SPOTIFY)) intent.setPackage(SPOTIFY)
        if (intent.resolveActivity(pm) == null) return phrases.noMusicApp()
        return start(intent) ?: phrases.playing(query)
    }

    /** On the app the driver named, and nowhere else. */
    private fun playOn(app: MusicApp, query: String): String {
        val (pkg, name) = when (app) {
            MusicApp.SPOTIFY -> SPOTIFY to "Spotify"
        }
        val intent = searchIntent(query).setPackage(pkg)
        if (!isEnabled(pkg) || intent.resolveActivity(pm) == null) return phrases.musicAppUnavailable(name)
        return start(intent) ?: if (query.isEmpty()) phrases.opening(name) else phrases.playing(query)
    }

    /** An empty [query] asks the app to play whatever it thinks best. */
    private fun searchIntent(query: String) = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
        .putExtra(SearchManager.QUERY, query)
        .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")

    // --- Volume -------------------------------------------------------------
    // QF units keep the real volume in the MCU and lock Android's volume calls for
    // apps (docs/FINDINGS.md): there we move the MCU's volume. Elsewhere, Android's
    // music volume; when its index doesn't move we say so (silence looked like
    // "understood but did nothing") and log what Android reports.

    private fun adjustVolume(direction: Int): String? {
        mcu?.let { mcu -> mcuCall { adjustMcu(mcu, direction) }?.let { return it.text } }
        val before = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val wasMuted = audio.isStreamMute(AudioManager.STREAM_MUSIC)
        repeat(if (direction == AudioManager.ADJUST_MUTE) 1 else VOLUME_STEPS) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        }
        val after = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val moved = if (direction == AudioManager.ADJUST_MUTE) wasMuted || audio.isStreamMute(AudioManager.STREAM_MUSIC) else after != before
        if (moved) return null
        logVolume("adjust $direction", before, after)
        return phrases.volumeUnchanged()
    }

    private fun setVolume(percent: Int): String {
        mcu?.let { mcu -> mcuCall { setMcu(mcu, percent) }?.let { return it.text ?: phrases.volume(percent) } }
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val index = (max * percent.coerceIn(0, 100) / 100.0).roundToInt()
        val before = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, index, AudioManager.FLAG_SHOW_UI)
        val after = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (after == index) return phrases.volume(percent)
        logVolume("set $index", before, after)
        return phrases.volumeUnchanged()
    }

    /** What to say after an MCU call ([text] null = nothing). */
    private class Reply(val text: String?)

    /** Runs an MCU volume call; null when it failed, so the caller falls back to Android's volume. */
    private fun mcuCall(block: () -> String?): Reply? = try {
        Reply(block())
    } catch (e: ReflectiveOperationException) {
        Log.w(TAG, "MCU volume call failed; using Android's", e)
        null
    } catch (e: RuntimeException) {
        Log.w(TAG, "MCU volume call failed; using Android's", e)
        null
    }

    private fun adjustMcu(mcu: McuVolume, direction: Int): String? {
        if (direction == AudioManager.ADJUST_MUTE) {
            mcu.mute(true)
            return null
        }
        if (direction == AudioManager.ADJUST_RAISE && mcu.isMuted()) mcu.mute(false)
        val before = mcu.get()
        val target = (before + direction * MCU_STEPS).coerceIn(0, McuVolume.MAX)
        mcu.set(target)
        val after = mcu.get()
        if (after == target) return null
        Log.i(TAG, "MCU volume $before → $target did not take: reads $after")
        return phrases.volumeUnchanged()
    }

    private fun setMcu(mcu: McuVolume, percent: Int): String {
        val target = (McuVolume.MAX * percent.coerceIn(0, 100) / 100.0).roundToInt()
        if (target > 0 && mcu.isMuted()) mcu.mute(false)
        mcu.set(target)
        val after = mcu.get()
        if (after == target) return phrases.volume(percent)
        Log.i(TAG, "MCU volume $target did not take: reads $after")
        return phrases.volumeUnchanged()
    }

    private fun logVolume(what: String, before: Int, after: Int) {
        Log.i(
            TAG,
            "Volume $what did not take: STREAM_MUSIC $before → $after of ${audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)}, " +
                "fixed=${audio.isVolumeFixed}, mode=${audio.mode}",
        )
    }

    // --- Apps ---------------------------------------------------------------

    private fun openApp(name: String): String {
        val candidates = launcherApps()
        val match = AppMatcher.best(name, candidates, language.appAliases)
        if (match == null) {
            // Which labels the unit has, so the next alias is a fact, not a guess.
            Log.i(TAG, "No app for \"$name\". Launcher apps: ${candidates.joinToString { it.label }}")
            return phrases.appNotFound(name)
        }
        return launch(match) ?: phrases.opening(match.loadLabel(pm).toString())
    }

    /**
     * Opens the radio app, and tunes it when we know how: the QF radio takes a broadcast
     * while its screen exists (docs/FINDINGS.md). Other radio apps open and we say we
     * can't tune them.
     */
    private fun radio(tenthsMhz: Int?): String {
        val candidates = launcherApps()
        val match = RADIO_NAMES.firstNotNullOfOrNull { AppMatcher.best(it, candidates, emptyMap()) }
        if (match == null) {
            Log.i(TAG, "No radio app. Launcher apps: ${candidates.joinToString { it.label }}")
            return phrases.noRadioApp()
        }
        val blocked = launch(match)
        if (tenthsMhz == null) return blocked ?: phrases.opening(match.loadLabel(pm).toString())
        if (match.activityInfo.packageName != QfHeadUnit.RADIO_PACKAGE) return blocked ?: phrases.radioCannotTune(tenthsMhz)
        val tune = QfHeadUnit.tuneIntent(tenthsMhz)
        context.sendBroadcast(tune) // the radio screen is already there
        main.postDelayed({ context.sendBroadcast(tune) }, RADIO_TUNE_DELAY_MS) // it registers when it opens
        return blocked ?: phrases.tuningRadio(tenthsMhz)
    }

    private fun launcherApps(): List<AppMatcher.Candidate<ResolveInfo>> {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcher, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .map { AppMatcher.Candidate(it.loadLabel(pm).toString(), it) }
    }

    /** Starts the matched activity itself: vendor packages often hold several launcher entries (radio, Bluetooth, camera). */
    private fun launch(match: ResolveInfo): String? {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(match.activityInfo.packageName, match.activityInfo.name))
        return start(intent)
    }

    // --- Helpers ------------------------------------------------------------

    /**
     * Starts [intent]; returns a reply when Android won't let us. From the background,
     * Android 10+ drops activity starts silently unless we hold "display over other apps".
     */
    private fun start(intent: Intent): String? {
        if (!AssistantState.uiVisible && !AndroidSettings.canDrawOverlays(context)) {
            return phrases.needsBackgroundPermission()
        }
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return null
    }

    /** Installed and not turned off: a disabled app still has a package. */
    private fun isEnabled(pkg: String) = try {
        pm.getApplicationInfo(pkg, 0).enabled
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private companion object {
        const val TAG = "ActionExecutor"
        const val WAZE = "com.waze"
        const val MAPS = "com.google.android.apps.maps"
        const val SPOTIFY = "com.spotify.music"
        const val VOLUME_STEPS = 2
        const val MCU_STEPS = 3
        const val RADIO_TUNE_DELAY_MS = 1500L
        val RADIO_NAMES = listOf("radio", "fm", "tuner")
    }
}
