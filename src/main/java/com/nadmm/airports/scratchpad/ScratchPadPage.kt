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

package com.nadmm.airports.scratchpad

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** A form has one page size in dp. The visible window can change independently of the form. */
internal data class PadSize(val width: Float, val height: Float) {
    fun encode() = "$width,$height"

    /** Keep the form fixed. Ink added beyond its edges must also be reachable and exportable. */
    fun including(strokes: List<Stroke>, legacy: PadSize? = null): PadSize {
        var right = max(width, legacy?.width ?: 0f)
        var bottom = max(height, legacy?.height ?: 0f)
        for (stroke in strokes) {
            right = max(right, stroke.right)
            bottom = max(bottom, stroke.bottom)
        }
        return PadSize(right, bottom)
    }

    /** Bound the PNG bitmap on very large displays, scaling the entire page uniformly. */
    fun exportScale(density: Float): Float =
        minOf(density, sqrt(8_000_000f / width / height), 8192f / max(width, height))

    fun pixels(scale: Float) = ceil(width * scale).toInt().coerceAtLeast(1) to
        ceil(height * scale).toInt().coerceAtLeast(1)

    companion object {
        fun fromPixels(width: Int, height: Int, density: Float) = PadSize(width / density, height / density)

        fun parse(saved: String?): PadSize? {
            val parts = saved?.split(',') ?: return null
            if (parts.size != 2) return null
            val width = parts[0].toFloatOrNull() ?: return null
            val height = parts[1].toFloatOrNull() ?: return null
            return if (width.isFinite() && height.isFinite() && min(width, height) > 0f) PadSize(width, height) else null
        }
    }
}

internal data class PadOffset(val x: Float = 0f, val y: Float = 0f) {
    fun clamped(page: PadSize, window: PadSize) = PadOffset(
        x.coerceIn(0f, max(page.width - window.width, 0f)),
        y.coerceIn(0f, max(page.height - window.height, 0f)),
    )
}
