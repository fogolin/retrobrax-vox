// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.retrobrax.vox.Settings

/**
 * Starts listening when the unit boots or the app is updated, if the user wants that.
 * Head units that sleep instead of shutting down may not send BOOT_COMPLETED on ignition;
 * discovery tells us their "ACC on" broadcast (docs/roadmap/ROADMAP.md).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in STARTERS || !Settings(context).startOnBoot) return
        try {
            VoiceService.start(context)
        } catch (e: RuntimeException) {
            // Android 14+ won't start a microphone service from a boot broadcast.
            Log.w(TAG, "Couldn't start on ${intent.action}", e)
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
        val STARTERS = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)
    }
}
