// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.actions

/**
 * Places a phone call. Head units route calls through the vendor's Bluetooth
 * app, whose interface differs per unit: scripts/adb-discovery.sh finds it
 * (docs/roadmap/ROADMAP.md "Calls").
 */
fun interface CallHandler {
    /** Returns false when it couldn't place the call. */
    fun call(contact: String): Boolean
}

/** Until discovery tells us how the unit places calls. */
object UnsupportedCallHandler : CallHandler {
    override fun call(contact: String) = false
}
