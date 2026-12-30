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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import kotlin.math.max
import kotlin.math.roundToInt

/** Input and the viewport use pixels. The form, pan offset and saved ink always use dp. */
internal class ScratchPadViewport(
    val pad: ScratchPad,
    val pixels: IntSize,
    val density: Float,
    private val legacy: PadSize?,
) {
    val window = PadSize(pixels.width / density, pixels.height / density)
    var extent = window
        private set

    /** Recompute only for a resize or committed edit. A partial erase must never move the paper. */
    fun refresh() {
        val strokes = pad.strokes
        if (pad.size == null || (strokes.isEmpty && !strokes.canUndo && !strokes.canRedo)) pad.size = window
        extent = checkNotNull(pad.size).including(strokes.strokes, legacy.takeIf { strokes.background })
        pad.offset = pad.offset.clamped(extent, window)
    }

    /** Appending ink can only grow the page. Avoid scanning the full history on each pen lift. */
    fun include(stroke: Stroke) {
        extent = PadSize(max(extent.width, stroke.right), max(extent.height, stroke.bottom))
    }

    fun position(point: Offset) = Offset(
        point.x.coerceIn(0f, pixels.width.toFloat()) / density + pad.offset.x,
        point.y.coerceIn(0f, pixels.height.toFloat()) / density + pad.offset.y,
    )

    fun pan(delta: Offset) {
        pad.offset = PadOffset(
            pad.offset.x - delta.x / density, pad.offset.y - delta.y / density,
        ).clamped(extent, window)
    }

    /** Let a line start at either edge near the last writing position. Keep Back available elsewhere. */
    fun writingArea(y: Float): Rect {
        val band = minOf(pixels.height, (200 * density).roundToInt())
        val top = (y.roundToInt() - band / 2).coerceIn(0, pixels.height - band)
        return Rect(0f, top.toFloat(), pixels.width.toFloat(), (top + band).toFloat())
    }
}
