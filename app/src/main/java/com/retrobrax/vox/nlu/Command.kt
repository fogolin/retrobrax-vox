// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

/**
 * What the user asked for, independent of language. Text slots keep the words
 * as spoken (lowercase, accents kept), so replies read naturally; matching code
 * folds them itself.
 */
sealed interface Command {
    data class Navigate(val destination: String) : Command
    data class NavigateSaved(val place: SavedPlace) : Command

    data object Play : Command
    data object Pause : Command
    data object Next : Command
    data object Previous : Command

    /** Music by name. [on] null = the unit's own library; an empty [query] = anything, on the app named. */
    data class PlaySearch(val query: String, val on: MusicApp? = null) : Command

    data object VolumeUp : Command
    data object VolumeDown : Command
    data object Mute : Command
    data class VolumeSet(val percent: Int) : Command

    data class OpenApp(val name: String) : Command

    /** The unit's radio; [tenthsMhz] 891 = FM 89.1, null = just the radio. */
    data class Radio(val tenthsMhz: Int?) : Command {
        companion object {
            /** FM band, 87.5–108.0 MHz. */
            val FM = 875..1080
        }
    }
    data class Call(val contact: String) : Command

    data object Cancel : Command

    /** Nothing matched. [text] is the recognized text, unchanged. */
    data class Unknown(val text: String) : Command
}

enum class SavedPlace { HOME, WORK }

/** A music app the driver can name ("toca … no Spotify"). */
enum class MusicApp { SPOTIFY }
