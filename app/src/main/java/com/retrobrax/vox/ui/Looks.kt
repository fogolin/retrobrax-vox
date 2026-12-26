// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.ui

import android.content.Context
import android.util.TypedValue
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import com.retrobrax.vox.R

/** The app's colours and font: a theme that fills in every role of values/attrs.xml (docs/DESIGN.md). */
class Look(val id: String, @param:StringRes val label: Int, @param:StyleRes val theme: Int)

/** The looks of this build, the app's own first. */
object Looks {
    val all: List<Look> = listOf(Look("retrobrax", R.string.look_retrobrax, R.style.Theme_Vox)) + BUILD_LOOKS

    /** The look kept in the settings, or the app's own when this build doesn't have it. */
    fun byId(id: String?): Look = all.firstOrNull { it.id == id } ?: all.first()

    /** One of the look's colours (R.attr.vox…), from an activity or a view's context. */
    @ColorInt
    fun colour(context: Context, @AttrRes role: Int): Int {
        val value = TypedValue()
        context.theme.resolveAttribute(role, value, true)
        return value.data
    }
}
