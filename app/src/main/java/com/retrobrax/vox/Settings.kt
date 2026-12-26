// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox

import android.content.Context
import androidx.core.content.edit
import com.retrobrax.vox.lang.LanguagePack
import com.retrobrax.vox.lang.Languages
import java.util.Locale

/** User settings, in app-private SharedPreferences (never backed up: they hold addresses). */
class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var languageId: String
        get() = prefs.getString(KEY_LANGUAGE, null) ?: Languages.forLocale(Locale.getDefault()).id
        set(value) = prefs.edit { putString(KEY_LANGUAGE, value) }

    val language: LanguagePack get() = Languages.byId(languageId)

    var wakeWordEnabled: Boolean
        get() = prefs.getBoolean(KEY_WAKE, true)
        set(value) = prefs.edit { putBoolean(KEY_WAKE, value) }

    var homeAddress: String
        get() = prefs.getString(KEY_HOME, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_HOME, value.trim()) }

    var workAddress: String
        get() = prefs.getString(KEY_WORK, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_WORK, value.trim()) }

    /** [NAV_WAZE] or [NAV_MAPS]: tried first; the other is the fallback. */
    var navigationApp: String
        get() = prefs.getString(KEY_NAV, NAV_WAZE) ?: NAV_WAZE
        set(value) = prefs.edit { putString(KEY_NAV, value) }

    var startOnBoot: Boolean
        get() = prefs.getBoolean(KEY_BOOT, true)
        set(value) = prefs.edit { putBoolean(KEY_BOOT, value) }

    var speakReplies: Boolean
        get() = prefs.getBoolean(KEY_SPEAK, true)
        set(value) = prefs.edit { putBoolean(KEY_SPEAK, value) }

    /** [MIC_VOICE_RECOGNITION], [MIC_DEFAULT] or [MIC_CALL]: units differ in which one is loud enough. */
    var micSource: String
        get() = prefs.getString(KEY_MIC_SOURCE, MIC_VOICE_RECOGNITION) ?: MIC_VOICE_RECOGNITION
        set(value) = prefs.edit { putString(KEY_MIC_SOURCE, value) }

    /** Raise a quiet mic in software (stt/AutoGain). */
    var autoGain: Boolean
        get() = prefs.getBoolean(KEY_AUTO_GAIN, true)
        set(value) = prefs.edit { putBoolean(KEY_AUTO_GAIN, value) }

    /** Keep the audio of the last commands for diagnosis (stt/CaptureStore). Off by default: it is the driver's voice. */
    var captureAudio: Boolean
        get() = prefs.getBoolean(KEY_CAPTURE, false)
        set(value) = prefs.edit { putBoolean(KEY_CAPTURE, value) }

    /** The id of the screen's look (ui/Looks). */
    var look: String?
        get() = prefs.getString(KEY_LOOK, null)
        set(value) = prefs.edit { putString(KEY_LOOK, value) }

    companion object {
        const val NAV_WAZE = "waze"
        const val NAV_MAPS = "maps"

        const val MIC_VOICE_RECOGNITION = "voice_recognition"
        const val MIC_DEFAULT = "mic"
        const val MIC_CALL = "voice_communication"

        private const val KEY_LANGUAGE = "language"
        private const val KEY_WAKE = "wake_word_enabled"
        private const val KEY_HOME = "home_address"
        private const val KEY_WORK = "work_address"
        private const val KEY_NAV = "navigation_app"
        private const val KEY_BOOT = "start_on_boot"
        private const val KEY_SPEAK = "speak_replies"
        private const val KEY_MIC_SOURCE = "mic_source"
        private const val KEY_AUTO_GAIN = "auto_gain"
        private const val KEY_CAPTURE = "capture_audio"
        private const val KEY_LOOK = "look"
    }
}
