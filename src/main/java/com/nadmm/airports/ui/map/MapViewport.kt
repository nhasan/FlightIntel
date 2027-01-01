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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize

/** The map starts below the app bar and tabs. Tiles always fill [size], including the unsafe edges. */
internal fun WindowInsets.mapViewport(
    size: IntSize, density: Density, direction: LayoutDirection, popup: Boolean,
): MapViewport {
    val left = getLeft(density, direction).coerceIn(0, size.width)
    val right = (size.width - getRight(density, direction)).coerceIn(left, size.width)
    val bottom = (size.height - getBottom(density)).coerceIn(0, size.height)
    val safe = Rect(left.toFloat(), 0f, right.toFloat(), bottom.toFloat())
    return MapViewport(size.toSize(), safe, density, popup)
}

/** osmdroid projects into full-map pixels. Compose places cards and buttons inside the safe area. */
internal data class MapViewport(val size: Size, val safe: Rect, val density: Density, val popup: Boolean) {
    val pixelsPerDp = density.density
    val safeDp = Rect(safe.topLeft / pixelsPerDp, safe.bottomRight / pixelsPerDp)
    val controls = mapControlLayout(Rect(Offset.Zero, safeDp.size), popup)
    val buttons = with(controls.bounds) {
        Rect(topLeft * pixelsPerDp + safe.topLeft, bottomRight * pixelsPerDp + safe.topLeft)
    }
    val labels = safe.mapLabelArea(pixelsPerDp)
    val scale = mapScaleBounds(safe, pixelsPerDp)

    /** Fit to the full tile surface, leaving at least half of the shorter side for the map. */
    fun fitPadding(margin: Dp = 32.dp): Int = with(density) {
        minOf(margin.toPx().toInt(), size.minDimension.toInt() / 4)
    }

    fun popupAnchor(projected: Offset): Offset = projected - safe.topLeft

    fun cardOnMap(boundsDp: Rect): Rect = boundsDp.translate(safeDp.topLeft)

    /** Modal sheets are centered in the full window, including the map's bottom inset. */
    fun sheetBounds(sheet: IntSize): Rect? {
        if (sheet == IntSize.Zero) return null
        val left = (size.width - sheet.width) / 2
        return Rect(Offset(left, size.height - sheet.height) / pixelsPerDp, sheet.toSize() / pixelsPerDp)
    }
}
