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
import com.retrobrax.vox.nlu.SavedPlace
import com.retrobrax.vox.service.AssistantState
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

    override fun execute(command: Command): String? = try {
        when (command) {
            is Command.Navigate -> navigate(command.destination)
            is Command.NavigateSaved -> navigateSaved(command.place)

            Command.Play -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            Command.Pause -> mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
            Command.Next -> mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            Command.Previous -> mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            is Command.PlaySearch -> playSearch(command.query)

            Command.VolumeUp -> adjustVolume(AudioManager.ADJUST_RAISE)
            Command.VolumeDown -> adjustVolume(AudioManager.ADJUST_LOWER)
            Command.Mute -> adjustVolume(AudioManager.ADJUST_MUTE)
            is Command.VolumeSet -> setVolume(command.percent)

            is Command.OpenApp -> openApp(command.name)
            is Command.Call -> if (callHandler.call(command.contact)) null else phrases.callsNotReady()

            Command.Cancel -> phrases.cancelled()
            is Command.Unknown -> phrases.didNotUnderstand()
        }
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

    private fun playSearch(query: String): String {
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(SearchManager.QUERY, query)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
        if (isInstalled(SPOTIFY)) intent.setPackage(SPOTIFY)
        if (intent.resolveActivity(pm) == null) return phrases.noMusicApp()
        return start(intent) ?: phrases.playing(query)
    }

    // --- Volume -------------------------------------------------------------
    // Some head units route volume through the vendor MCU instead of STREAM_MUSIC.
    // If these don't move the unit's volume, discovery will tell us its broadcast.

    private fun adjustVolume(direction: Int): String? {
        repeat(if (direction == AudioManager.ADJUST_MUTE) 1 else VOLUME_STEPS) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        }
        return null
    }

    private fun setVolume(percent: Int): String {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val index = (max * percent.coerceIn(0, 100) / 100.0).roundToInt()
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, index, AudioManager.FLAG_SHOW_UI)
        return phrases.volume(percent)
    }

    // --- Apps ---------------------------------------------------------------

    private fun openApp(name: String): String {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val candidates = pm.queryIntentActivities(launcher, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .map { AppMatcher.Candidate(it.loadLabel(pm).toString(), it) }
        val match: ResolveInfo = AppMatcher.best(name, candidates, language.appAliases)
            ?: return phrases.appNotFound(name)
        // The matched activity itself: vendor packages often hold several launcher
        // entries (radio, Bluetooth, camera), and the package's default may be another.
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(match.activityInfo.packageName, match.activityInfo.name))
        return start(intent) ?: phrases.opening(match.loadLabel(pm).toString())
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

    private fun isInstalled(pkg: String) = try {
        pm.getPackageInfo(pkg, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private companion object {
        const val TAG = "ActionExecutor"
        const val WAZE = "com.waze"
        const val MAPS = "com.google.android.apps.maps"
        const val SPOTIFY = "com.spotify.music"
        const val VOLUME_STEPS = 2
    }
}
