// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.actions

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * The QF (Qianfeng) firmware's own interfaces, as read from the QF001 update package
 * (docs/FINDINGS.md). Everything is looked up at run time: on other units it is absent
 * and the caller falls back to plain Android.
 */
internal object QfHeadUnit {
    /** The vendor radio app; it tunes on [tuneIntent] while its screen exists. */
    const val RADIO_PACKAGE = "com.android.fmradio.ext"
    private const val TUNE_ACTION = "ailit.set.radio.frequency"

    /**
     * The vendor Bluetooth app announces calls on the unit's external Bluetooth module with
     * these; Android's audio mode stays normal during them.
     */
    const val CALL_START = "com.qf.action.PHONE_CALL_START"
    const val CALL_END = "com.qf.action.PHONE_CALL_END"
    private const val MCU_SERVICE = "mcu_service"
    private const val TAG = "QfHeadUnit"

    /** Tunes the vendor radio to FM [tenthsMhz] (891 = 89.1 MHz): `band` "fm", `freq` in MHz. */
    fun tuneIntent(tenthsMhz: Int): Intent = Intent(TUNE_ACTION)
        .setPackage(RADIO_PACKAGE)
        .putExtra("band", "fm")
        .putExtra("freq", tenthsMhz / 10f)

    /** The MCU's volume, or null when this unit has no QF MCU service. */
    // A vendor service name, not one of Context's constants.
    @SuppressLint("WrongConstant")
    fun mcuVolume(context: Context): McuVolume? = try {
        context.getSystemService(MCU_SERVICE)?.let(::McuVolume)?.takeIf { it.works() }
    } catch (e: RuntimeException) {
        Log.w(TAG, "No usable $MCU_SERVICE", e)
        null
    }
}

/**
 * The unit's master volume, 0..[MAX], kept by the MCU: the one the knob and the vendor's
 * volume bar move. Android's music volume is a separate mix level the firmware locks
 * for apps. Calls `android.qf.mcu.McuManager` (public in the vendor framework) by reflection.
 */
internal class McuVolume(private val manager: Any) {
    private val type = manager.javaClass

    fun get(): Int = (call("RPC_GetVolume") as Byte).toInt() and 0xFF

    fun set(level: Int) {
        call("RPC_SetVolume", level.coerceIn(0, MAX).toByte())
    }

    fun isMuted(): Boolean = call("RPC_GetVolumeMute") as Boolean

    fun mute(on: Boolean) {
        call("RPC_SetVolumeMute", on)
    }

    internal fun works(): Boolean = try {
        get()
        true
    } catch (e: ReflectiveOperationException) {
        Log.w("McuVolume", "MCU volume calls unavailable", e)
        false
    }

    private fun call(name: String, vararg args: Any): Any? {
        val params = args.map {
            when (it) {
                is Byte -> java.lang.Byte.TYPE
                is Boolean -> java.lang.Boolean.TYPE
                else -> it.javaClass
            }
        }.toTypedArray()
        return type.getMethod(name, *params).invoke(manager, *args)
    }

    companion object {
        /** The vendor's volume keys stop at 32 (`MiscService.processVolume`). */
        const val MAX = 32
    }
}
