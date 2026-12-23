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

package com.nadmm.airports.afd.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.ui.map.FacilityMarker
import com.nadmm.airports.ui.map.MappedFacility
import com.nadmm.airports.ui.map.mapActionBounds
import com.nadmm.airports.ui.map.mapPoint

internal class AirportMarker(val airport: AirportListDataModel) : FacilityMarker {
    override val id = airport.siteNumber
    override var center = Offset.Zero
    override var bounds = Rect.Zero
    val closed = airport.status == "CI" || airport.status == "CP"
    val heliport = airport.siteNumber.endsWith('H')
    val heading = airport.longestRunway?.trueHeading?.takeIf { airport.operational && !heliport }

    private val label = AirportLabel(airport)
    val identifier = AirportBlock(label.identifier)
    // Near a map edge the name may be too wide even when all the other information fits.
    val details = buildList {
        val short = listOf(label.compact.first()) + label.full.drop(1)
        if (label.full != short) add(AirportBlock(label.full, 10.0))
        if (short != label.radio) add(AirportBlock(short, 10.0))
        if (label.radio != label.compact) add(AirportBlock(label.radio, 9.0))
        if (label.compact != label.identifier) add(AirportBlock(label.compact, 7.0))
    }
    var block = identifier
    var symbol = Rect.Zero
}

/** Use stable draw order even when the user changes the sort order on List. */
internal fun airportMarkers(rows: List<AirportListDataModel>) = rows.mapNotNull { airport ->
    val point = mapPoint(airport.latitude, airport.longitude) ?: return@mapNotNull null
    MappedFacility(point, AirportMarker(airport))
}.sortedWith(compareBy<MappedFacility<AirportMarker>> { it.marker.airport.code }.thenBy { it.marker.id })

internal const val AIRPORT_RADIUS = 9f
internal const val AIRPORT_HALO = AIRPORT_RADIUS + 1.5f
internal const val SELECTED_RADIUS = 15f
internal const val FIELD_LINE_HEIGHT = 14f

internal class AirportBlock(val lines: List<String>, val minZoom: Double = 0.0) {
    private var width = 0f
    val halfHeight = lines.size * FIELD_LINE_HEIGHT / 2 + 2f

    fun halfWidth(measure: (List<String>) -> Float): Float {
        if (width == 0f) width = measure(lines) / 2 + 3f
        return width
    }
}

/** Reserve symbols and identifiers first. Never take a neighbor's code away to fit a larger data block. */
internal fun layoutAirports(
    visible: List<AirportMarker>, viewport: Rect, origin: Offset?, selected: String?, zoom: Double,
    measure: (List<String>) -> Float, card: Rect? = null,
) {
    val popup = card?.inflate(4f)
    val actions = mapActionBounds(viewport)
    val location = origin?.let { Rect(it, 8f) }
    for (marker in visible) {
        marker.bounds = Rect.Zero
        marker.block = marker.identifier
        marker.symbol = Rect(marker.center, if (marker.id == selected) SELECTED_RADIUS else AIRPORT_HALO)
    }

    fun place(marker: AirportMarker, block: AirportBlock): Boolean {
        val width = block.halfWidth(measure)
        val height = block.halfHeight
        fun fits(x: Float, y: Float): Boolean {
            val rect = Rect(x - width, y - height, x + width, y + height)
            if (rect.left < viewport.left || rect.right > viewport.right ||
                rect.top < viewport.top || rect.bottom > viewport.bottom - 26f ||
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
        val dy = marker.symbol.height / 2 + height + 2f
        return fits(x, y + dy) || fits(x, y - dy)
            || fits(x + dx, y) || fits(x - dx, y)
            || fits(x + width, y + dy) || fits(x - width, y + dy)
            || fits(x + width, y - dy) || fits(x - width, y - dy)
    }

    for (marker in visible) {
        if (popup != null && popup.overlaps(marker.symbol)) continue
        if (marker.airport.code.isNotBlank()) place(marker, marker.identifier)
    }
    for (marker in visible) {
        if (marker.bounds.isEmpty) continue
        for (block in marker.details) {
            if (zoom >= block.minZoom && place(marker, block)) break
        }
    }
}
