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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

internal abstract class SectionalMarker(
    override val id: String, code: String, val symbolRadius: Float = SYMBOL_HALO,
    private val symbolAscent: Float = symbolRadius,
) : FacilityMarker {
    override var center = Offset.Zero
    override var bounds = Rect.Zero
    val identifier = SectionalBlock(listOf(code))
    abstract val details: List<SectionalBlock>
    var block = identifier
    val visibleBlock get() = if (bounds.isEmpty) null else block
    var symbol = Rect.Zero

    fun symbolBounds(selected: Boolean = false): Rect {
        val radius = if (selected) maxOf(symbolRadius, SELECTED_RADIUS) else symbolRadius
        return Rect(center.x - radius, center.y - maxOf(symbolAscent, radius), center.x + radius, center.y + radius)
    }
}

internal const val SYMBOL_HALO = 10.5f
internal const val SELECTED_RADIUS = 15f
internal const val FIELD_LINE_HEIGHT = 14f

internal class SectionalBlock(val lines: List<String>, val minZoom: Double = 0.0) {
    val halfHeight = lines.size * FIELD_LINE_HEIGHT / 2 + 2f
}

/** Reserve symbols and identifiers first. Never take a neighbor's code away to fit a larger data block. */
internal fun layoutSectionalLabels(
    visible: List<SectionalMarker>, viewport: Rect, origin: Offset?, selected: String?, zoom: Double,
    measure: (List<String>) -> Float, card: Rect? = null,
) {
    val popup = card?.inflate(4f)
    val actions = mapActionBounds(viewport, popup = selected != null)
    val location = origin?.let { Rect(it, 8f) }
    for (marker in visible) {
        marker.bounds = Rect.Zero
        marker.block = marker.identifier
        marker.symbol = marker.symbolBounds(selected = marker.id == selected)
    }

    fun place(marker: SectionalMarker, block: SectionalBlock): Boolean {
        val width = measure(block.lines) / 2 + 3f
        val height = block.halfHeight
        fun fits(x: Float, y: Float): Boolean {
            val rect = Rect(x - width, y - height, x + width, y + height)
            if (rect.left < viewport.left || rect.right > viewport.right ||
                rect.top < viewport.top || rect.bottom > viewport.bottom - MAP_SCALE_CLEARANCE ||
                rect.overlaps(actions) || (location != null && rect.overlaps(location)) ||
                (popup != null && rect.overlaps(popup))) return false
            if (visible.any { it !== marker && (rect.overlaps(it.symbol) || rect.overlaps(it.bounds)) }) return false
            marker.bounds = rect
            marker.block = block
            return true
        }

        val x = marker.center.x
        val y = marker.center.y
        val dx = marker.symbol.width / 2 + width + 2f
        val below = marker.symbol.bottom + height + 2f
        val above = marker.symbol.top - height - 2f
        return fits(x, below) || fits(x, above)
            || fits(x + dx, y) || fits(x - dx, y)
            || fits(x + width, below) || fits(x - width, below)
            || fits(x + width, above) || fits(x - width, above)
    }

    for (marker in visible) {
        if (popup != null && popup.overlaps(marker.symbol)) continue
        if (marker.identifier.lines.first().isNotBlank()) place(marker, marker.identifier)
    }
    for (marker in visible) {
        if (marker.bounds.isEmpty) continue
        for (block in marker.details) {
            if (zoom >= block.minZoom && place(marker, block)) break
        }
    }
}
