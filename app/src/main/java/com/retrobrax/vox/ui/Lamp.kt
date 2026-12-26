// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.ui

import androidx.annotation.DrawableRes
import com.retrobrax.vox.R
import com.retrobrax.vox.service.AssistantState.Phase
import com.retrobrax.vox.service.AssistantState.State

/** The lamp beside the status: a shape for each state as well as a colour, and always with its words. */
enum class Lamp(@param:DrawableRes val drawable: Int) {
    OK(R.drawable.lamp_ok),
    WARNING(R.drawable.lamp_warning),
    CRITICAL(R.drawable.lamp_critical),
    OFF(R.drawable.lamp_off),
    ;

    companion object {
        fun of(state: State): Lamp = when (state.phase) {
            Phase.ERROR -> CRITICAL
            Phase.STOPPED, Phase.LOADING, Phase.PAUSED -> OFF
            // It runs, but something is in its way: another app has the microphone.
            Phase.WAITING_FOR_WAKE_WORD, Phase.IDLE, Phase.LISTENING -> if (state.problem == null) OK else WARNING
        }
    }
}
