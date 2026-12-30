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

package com.nadmm.airports.ui.map

import androidx.compose.ui.graphics.Path

internal const val TALL_OBSTACLE_AGL_FT = 1_000
internal const val ENLARGED_OBSTACLE_SCALE = 1.6f

/** The inverted V shared by the obstacle and NOTAM maps, anchored at its base in projected pixels. */
internal class ObstacleMark(tall: Boolean, density: Float, scale: Float) {
    val height = (if (tall) 20f else 14f) * density * scale
    val half = height * .3f

    fun addTo(path: Path, x: Float, base: Float) {
        path.moveTo(x - half, base)
        path.lineTo(x, base - height)
        path.lineTo(x + half, base)
    }
}
