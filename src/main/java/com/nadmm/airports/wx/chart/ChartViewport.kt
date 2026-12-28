/*
 * FlightIntel for Pilots
 *
 * Copyright 2026 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.wx.chart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize

/** Zoom relative to fit, with the point of interest in fractions of the original chart. */
internal data class ChartViewport(
    val image: IntSize = IntSize.Zero,
    val zoom: Float = FIT,
    val center: Offset = Offset(.5f, .5f),
) {
    // Keep the last position through a loading gap. A different image grid starts fitted.
    fun forImage(size: IntSize) = if (size == image || size == IntSize.Zero) this else ChartViewport(size)

    /** Resolve the saved point against the current window, without losing it on a temporary resize. */
    fun bounds(window: Size): Rect {
        if (image == IntSize.Zero || window.isEmpty()) return Rect.Zero
        val scale = minOf(window.width / image.width, window.height / image.height) * zoom
        val size = image.toSize() * scale
        val offset = Offset(center.x * size.width, center.y * size.height)
        return Rect(constrain(window.center - offset, size, window), size)
    }

    /** Map the chart pixel under the old finger centroid to the new centroid, up to the edges. */
    fun transform(
        window: Size, targetZoom: Float = zoom, focus: Offset = window.center, pan: Offset = Offset.Zero,
    ): ChartViewport {
        val current = bounds(window)
        if (current.isEmpty) return this
        val next = targetZoom.coerceIn(FIT, MAX_ZOOM)
        if (next == FIT) return ChartViewport(image)
        val factor = next / zoom
        val size = current.size * factor
        val origin = focus + (current.topLeft - focus) * factor + pan
        val offset = window.center - constrain(origin, size, window)
        return ChartViewport(image, next, Offset(offset.x / size.width, offset.y / size.height))
    }

    private fun constrain(origin: Offset, size: Size, window: Size): Offset {
        fun axis(value: Float, space: Float) = if (space >= 0) space / 2 else value.coerceIn(space, 0f)
        return Offset(axis(origin.x, window.width - size.width), axis(origin.y, window.height - size.height))
    }

    companion object {
        const val FIT = 1f
        const val DOUBLE_TAP_ZOOM = 3f
        const val MAX_ZOOM = 8f
    }
}
