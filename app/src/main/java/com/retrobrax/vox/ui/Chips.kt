// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.ui

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.RadioGroup
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.core.view.children
import com.retrobrax.vox.R

/** One choice of a [ChipGroup], with a check while it is the chosen one. */
class Chip(context: Context, attrs: AttributeSet? = null) : AppCompatRadioButton(context, attrs) {
    override fun setChecked(checked: Boolean) {
        super.setChecked(checked)
        // Not a drawable with states: the text is measured with the check only if it is set.
        setCompoundDrawablesRelativeWithIntrinsicBounds(if (checked) R.drawable.ic_check else 0, 0, 0, 0)
    }
}

/** Radio buttons side by side, on as many lines as they need: a language more doesn't push the others off the screen. */
class ChipGroup(context: Context, attrs: AttributeSet? = null) : RadioGroup(context, attrs) {
    private val gap = (GAP_DP * resources.displayMetrics.density).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val child = MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST)
        val any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        for (chip in children) chip.measure(child, any)
        setMeasuredDimension(width, place(width) { _, _, _ -> })
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        place(r - l) { chip, x, y -> chip.layout(x, y, x + chip.measuredWidth, y + chip.measuredHeight) }
    }

    /** Where each chip goes in [width]; returns the height they take. */
    private fun place(width: Int, at: (chip: View, x: Int, y: Int) -> Unit): Int {
        var x = 0
        var y = 0
        var line = 0
        for (chip in children) {
            if (x > 0 && x + chip.measuredWidth > width) {
                x = 0
                y += line + gap
                line = 0
            }
            at(chip, x, y)
            x += chip.measuredWidth + gap
            line = maxOf(line, chip.measuredHeight)
        }
        return y + line
    }

    private companion object {
        const val GAP_DP = 8
    }
}
