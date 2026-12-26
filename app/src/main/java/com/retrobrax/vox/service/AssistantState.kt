// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** What the voice service is doing, for the settings screen and the notification. */
object AssistantState {
    enum class Phase { STOPPED, LOADING, WAITING_FOR_WAKE_WORD, IDLE, LISTENING, PAUSED, ERROR }

    enum class Problem { NO_MIC_PERMISSION, MODEL_MISSING, MIC_BUSY, UNEXPECTED }

    data class State(
        val phase: Phase = Phase.STOPPED,
        val problem: Problem? = null,
        val lastHeard: String = "",
        val lastCommand: String = "",
        /** No text-to-speech voice for the language: replies are silent. */
        val voiceMissing: Boolean = false,
        /** The mic's recent peak in dBFS, before the gain; and the gain applied. */
        val micPeakDb: Float = -90f,
        val micGain: Float = 1f,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    /** True while the settings screen is in front: Android then lets us start other apps. */
    @Volatile var uiVisible: Boolean = false

    internal fun update(transform: (State) -> State) = _state.update(transform)
}
