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

import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.ui.map.MappedFacility
import com.nadmm.airports.ui.map.SectionalBlock
import com.nadmm.airports.ui.map.SectionalMarker
import com.nadmm.airports.ui.map.mapPoint

internal class AirportMarker(
    val airport: AirportListDataModel, val icon: AirportSymbol = airportSymbol(airport),
) : SectionalMarker(airport.siteNumber, airport.faa, icon.symbolRadius, icon.symbolAscent) {
    override val isSearchOrigin get() = airport.isSearchOrigin
    override val replacesOriginDot get() = isSearchOrigin
    private val label = AirportLabel(airport)
    // Near a map edge the name may be too wide even when all the other information fits.
    override val details = buildList {
        val short = listOf(label.compact.first()) + label.full.drop(1)
        if (label.full != short) add(SectionalBlock(label.full, 10.0))
        if (short != label.radio) add(SectionalBlock(short, 10.0))
        if (label.radio != label.compact) add(SectionalBlock(label.radio, 9.0))
        if (label.compact != identifier.lines) add(SectionalBlock(label.compact, 7.0))
    }
}

/** Use stable draw order even when the user changes the sort order on List. */
internal fun airportMarkers(rows: List<AirportListDataModel>) = rows.mapNotNull { airport ->
    val point = mapPoint(airport.latitude, airport.longitude) ?: return@mapNotNull null
    MappedFacility(point, AirportMarker(airport))
}.sortedWith(
    compareByDescending<MappedFacility<AirportMarker>> { it.marker.isSearchOrigin }
        .thenBy { it.marker.airport.faa }.thenBy { it.marker.id }
)
