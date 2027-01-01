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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import org.osmdroid.util.GeoPoint

/** Positions and tap bounds are in dp relative to the unpadded map view. */
internal interface FacilityMarker {
    val id: String
    val isSearchOrigin: Boolean get() = false
    val replacesOriginDot: Boolean get() = false
    var center: Offset
    val bounds: Rect
}

internal class MappedFacility<M : FacilityMarker>(val point: GeoPoint, val marker: M)

/** Filtering may swap one favorite for another without changing the count. Ignore list and report order. */
internal fun List<MappedFacility<*>>.sameLocationsAs(other: List<MappedFacility<*>>): Boolean {
    if (this === other) return true
    if (size != other.size) return false
    return mapTo(mutableSetOf()) { it.point } == other.mapTo(mutableSetOf()) { it.point }
}

/** Only coordinates inside the tile projection can be drawn or included in a fit. */
internal fun mapPoint(latitude: Double?, longitude: Double?): GeoPoint? {
    if (latitude == null || latitude !in -85.0511..85.0511 || longitude == null || longitude !in -180.0..180.0) {
        return null
    }
    return GeoPoint(latitude, longitude)
}

/** The overlay scales the entire canvas by the display density once. One drawing unit is one dp. */
internal val FacilityMapDensity = Density(1f)

/** Draw in the same dp coordinates used for layout and hit testing. The map owns the painter. */
internal interface FacilityPainter<M : FacilityMarker> {
    fun layout(
        visible: List<M>, viewport: Rect, zoom: Double, origin: Offset?, selected: String?, card: Rect?,
    )
    fun drawOrigin(scope: DrawScope) {}
    fun draw(scope: DrawScope, marker: M, selected: Boolean, hardwareAccelerated: Boolean)
    fun release()
}

/** A direct hit on a symbol takes precedence over a nearby label. Repeated taps cycle coincident facilities. */
internal fun pickFacility(markers: List<FacilityMarker>, point: Offset, selected: String?): String? {
    val nearest = markers.minByOrNull { (it.center - point).getDistanceSquared() } ?: return null
    val distance = (nearest.center - point).getDistance()
    if (distance > 12f) {
        markers.firstOrNull { point in it.bounds }?.let { return it.id }
        if (distance > 24f) return null
    }
    val group = markers.filter { (it.center - nearest.center).getDistanceSquared() <= 6f * 6f }
        .sortedWith(compareByDescending<FacilityMarker> { it.isSearchOrigin }.thenBy { it.id })
        .map { it.id }
    return group[(group.indexOf(selected) + 1) % group.size]
}
