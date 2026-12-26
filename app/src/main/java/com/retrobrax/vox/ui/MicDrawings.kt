// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import com.retrobrax.vox.R

/**
 * The display's sound wave: the microphone's own level, a bar for each reading, while Vox listens to a command. Dots,
 * still, the rest of the time, so that it never looks as if Vox heard when it doesn't.
 */
class WaveView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Looks.colour(context, R.attr.voxScreenLit)
        strokeCap = Paint.Cap.ROUND
        strokeWidth = BAR_DP * density
    }
    private val unlit = Paint(lit).apply { alpha = UNLIT_ALPHA }
    private val levels = ArrayDeque<Float>()

    /** The [level] just read, 0 to 1. Not [listening] clears the wave. */
    fun show(listening: Boolean, level: Float) {
        // "Remove animations" on the unit: the status and the button's ring say it alone.
        if (listening && ValueAnimator.areAnimatorsEnabled()) levels.addLast(level) else if (levels.isEmpty()) return else levels.clear()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val step = STEP_DP * density
        val bars = (width / step).toInt()
        while (levels.size > bars) levels.removeFirst()
        val middle = height / 2f
        val most = (height - lit.strokeWidth) / 2
        for (i in 0 until bars) {
            val x = step * i + step / 2
            val level = levels.getOrNull(i)
            // A line of no length is drawn as a dot: the ends are round.
            val half = most * (level ?: 0f)
            canvas.drawLine(x, middle - half, x, middle + half, if (level == null) unlit else lit)
        }
    }

    private companion object {
        const val BAR_DP = 4
        const val STEP_DP = 8
        const val UNLIT_ALPHA = 0x59
    }
}

/** Tabula's bar of 14 segments, for a ProgressBar: its level lights them from the start. */
class SegmentsDrawable(context: Context) : Drawable() {
    private val density = context.resources.displayMetrics.density
    private val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Looks.colour(context, R.attr.voxText) }
    private val empty = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Looks.colour(context, R.attr.voxRule) }

    override fun onLevelChange(level: Int): Boolean {
        invalidateSelf()
        return true
    }

    override fun draw(canvas: Canvas) {
        val gap = GAP_DP * density
        val width = (bounds.width() - gap * (SEGMENTS - 1)) / SEGMENTS
        val radius = RADIUS_DP * density
        val on = Math.round(level / MAX_LEVEL * SEGMENTS)
        for (i in 0 until SEGMENTS) {
            val x = bounds.left + i * (width + gap)
            canvas.drawRoundRect(x, bounds.top.toFloat(), x + width, bounds.bottom.toFloat(), radius, radius, if (i < on) lit else empty)
        }
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val SEGMENTS = 14
        const val GAP_DP = 3
        const val RADIUS_DP = 2

        /** A drawable's level goes from 0 to this. */
        const val MAX_LEVEL = 10_000f
    }
}
