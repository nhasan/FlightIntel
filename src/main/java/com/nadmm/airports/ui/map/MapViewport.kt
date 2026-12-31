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

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize

/** The map starts below the app bar and tabs. Tiles always fill [size], including the unsafe edges. */
internal fun WindowInsets.mapViewport(
    size: IntSize, density: Density, direction: LayoutDirection, popup: Boolean,
): MapViewport {
    val left = getLeft(density, direction).coerceIn(0, size.width)
    val right = (size.width - getRight(density, direction)).coerceIn(left, size.width)
    val bottom = (size.height - getBottom(density)).coerceIn(0, size.height)
    val safe = Rect(left.toFloat(), 0f, right.toFloat(), bottom.toFloat())
    return MapViewport(size.toSize(), safe, density.density, popup)
}

/** osmdroid projects into full-map pixels. Compose places cards and buttons inside the safe area. */
internal data class MapViewport(val size: Size, val safe: Rect, val density: Float, val popup: Boolean) {
    val safeDp = Rect(safe.topLeft / density, safe.bottomRight / density)
    val controls = mapControlLayout(Rect(Offset.Zero, safeDp.size), popup)
    val buttons = with(controls.bounds) {
        Rect(topLeft * density + safe.topLeft, bottomRight * density + safe.topLeft)
    }
    val labels = safe.mapLabelArea(density)
    val scale = mapScaleBounds(safe, density)

    fun popupAnchor(projected: Offset): Offset = projected - safe.topLeft

    fun cardOnMap(boundsDp: Rect): Rect = boundsDp.translate(safeDp.topLeft)

    companion object {
        val Empty = MapViewport(Size.Zero, Rect.Zero, 1f, false)
    }
}
