/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.nadmm.airports.scratchpad

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

internal enum class PadTool { DRAW, ERASE }

internal const val STROKE_DP = 2f
internal const val ERASER_DP = 10f

/** One contact sequence can commit at most one edit, even if a second finger turns it into a pan. */
internal class ScratchPadGesture(
    private val viewport: ScratchPadViewport,
    private val preview: (previous: Offset?, point: Offset) -> Unit,
) {
    private val strokes = viewport.pad.strokes
    private var points = FloatArray(128)
    private var count = 0
    private var centroid: Offset? = null
    var tool: PadTool? = null
        private set
    var last = Offset.Zero
        private set

    fun start(mode: PadTool, position: Offset) {
        cancel()
        tool = mode
        if (mode == PadTool.ERASE) strokes.startErase()
        move(position)
    }

    fun move(position: Offset) {
        val point = viewport.position(position)
        when (tool) {
            PadTool.DRAW -> {
                if (count > 0 && abs(point.x - last.x) < STROKE_DP && abs(point.y - last.y) < STROKE_DP) return
                preview(last.takeIf { count > 0 }, point)
                if (count == points.size) points = points.copyOf(count * 2)
                points[count++] = point.x
                points[count++] = point.y
            }
            PadTool.ERASE -> strokes.eraseAt(point.x, point.y, ERASER_DP)
            null -> return
        }
        last = point
    }

    fun pan(center: Offset) {
        if (tool != null) cancel()
        centroid?.let { viewport.pan(center - it) }
        centroid = center
    }

    fun finish(position: Offset): Boolean {
        val changed = when (tool) {
            PadTool.DRAW -> {
                move(position)
                strokes.add(Stroke(points.copyOf(count), STROKE_DP))
                true
            }
            PadTool.ERASE -> strokes.endErase()
            null -> false
        }
        tool = null
        centroid = null
        count = 0
        return changed
    }

    fun cancel() {
        if (tool == PadTool.ERASE) strokes.cancelErase()
        tool = null
        centroid = null
        count = 0
    }
}
