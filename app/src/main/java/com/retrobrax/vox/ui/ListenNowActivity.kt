// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.ui

import android.app.Activity
import android.os.Bundle
import com.retrobrax.vox.service.VoiceService

/**
 * Invisible activity: tells the service to listen right away, then closes.
 * Map the steering-wheel voice key to "Vox: falar" (en: "Vox: talk") in the head unit's key
 * settings, or it may be picked up automatically through the VOICE_COMMAND intent.
 */
class ListenNowActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VoiceService.start(this, VoiceService.ACTION_LISTEN_NOW)
        finish()
    }
}
