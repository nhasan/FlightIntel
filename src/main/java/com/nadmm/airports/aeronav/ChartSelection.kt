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

package com.nadmm.airports.aeronav

import kotlinx.serialization.Serializable

/** Persist only the user's choices. Never restore a catalog, a transfer or a list of PDFs from the task. */
@Serializable
internal data class ChartSelection(
    val cycle: String = "", val airport: Airport? = null, val pending: Action? = null,
    val regionExpansion: Map<String, Boolean> = emptyMap(),
) {
    @Serializable
    data class Airport(val faa: String, val identifier: String, val volume: String)

    @Serializable
    data class Action(val volume: String, val delete: Boolean)

    fun expanded(region: ChartRegion, showIndex: Boolean = false) =
        regionExpansion[region.code] ?: (showIndex || region.isHome)

    fun setExpanded(region: ChartRegion, expanded: Boolean) =
        copy(regionExpansion = regionExpansion + (region.code to expanded))

    fun select(faa: String, identifier: String, volume: ChartVolume) = copy(
        airport = Airport(faa, identifier, volume.code), pending = null,
        regionExpansion = regionExpansion + (volume.regionCode to true),
    )

    /** A new cycle can reuse both the volume name and the airport identifier. */
    fun inCatalog(catalog: ChartCatalog): ChartSelection {
        if (cycle != catalog.cycle.code) return ChartSelection(catalog.cycle.code)
        return copy(
            airport = airport?.takeIf { catalog.byAirport[it.faa] == it.volume },
            pending = pending?.takeIf { catalog.volume(it.volume) != null },
            regionExpansion = regionExpansion.filterKeys { code -> catalog.regions.any { it.code == code } },
        )
    }
}
