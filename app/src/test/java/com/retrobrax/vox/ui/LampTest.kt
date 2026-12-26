// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.ui

import com.retrobrax.vox.service.AssistantState.Phase
import com.retrobrax.vox.service.AssistantState.Problem
import com.retrobrax.vox.service.AssistantState.State
import org.junit.Assert.assertEquals
import org.junit.Test

class LampTest {
    @Test
    fun `green only while Vox can hear`() {
        val green = Phase.entries.filter { Lamp.of(State(phase = it)) == Lamp.OK }
        assertEquals(listOf(Phase.WAITING_FOR_WAKE_WORD, Phase.IDLE, Phase.LISTENING), green)
    }

    @Test
    fun `a busy microphone is a warning, and an error is critical whatever the problem`() {
        assertEquals(Lamp.WARNING, Lamp.of(State(phase = Phase.WAITING_FOR_WAKE_WORD, problem = Problem.MIC_BUSY)))
        assertEquals(Lamp.CRITICAL, Lamp.of(State(phase = Phase.ERROR, problem = Problem.NO_MIC_PERMISSION)))
        assertEquals(Lamp.CRITICAL, Lamp.of(State(phase = Phase.ERROR)))
    }
}
