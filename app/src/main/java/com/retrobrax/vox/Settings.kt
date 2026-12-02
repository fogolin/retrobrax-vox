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

    companion object {
        const val NAV_WAZE = "waze"
        const val NAV_MAPS = "maps"

        private const val KEY_LANGUAGE = "language"
        private const val KEY_WAKE = "wake_word_enabled"
        private const val KEY_HOME = "home_address"
        private const val KEY_WORK = "work_address"
        private const val KEY_NAV = "navigation_app"
        private const val KEY_BOOT = "start_on_boot"
        private const val KEY_SPEAK = "speak_replies"
    }
}
