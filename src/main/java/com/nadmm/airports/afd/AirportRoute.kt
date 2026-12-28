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

package com.nadmm.airports.afd

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The activity owns one airport. Save just the keys needed to reopen a page from the catalog. */
@Serializable
internal sealed interface AirportRoute : NavKey {
    @Serializable data class Details(val site: String) : AirportRoute
    @Serializable data class Communications(val contacts: Boolean) : AirportRoute
    @Serializable data class Runway(val id: String) : AirportRoute
    @Serializable data class Ils(val end: String, val system: String) : AirportRoute
    @Serializable data object NearbyNavaids : AirportRoute
    @Serializable data class Navaid(val station: AirportDestination.Navaid) : AirportRoute
}

/** Reject double taps and callbacks from the outgoing page during a transition. */
internal fun MutableList<AirportRoute>.openFrom(from: AirportRoute, next: AirportRoute): Boolean {
    if (lastOrNull() != from || from is AirportRoute.Details && from.site.isBlank()) return false
    val valid = when (next) {
        is AirportRoute.Details -> false
        is AirportRoute.Communications, AirportRoute.NearbyNavaids -> from is AirportRoute.Details
        is AirportRoute.Runway -> from is AirportRoute.Details && next.id.isNotBlank()
        is AirportRoute.Ils -> from is AirportRoute.Runway && next.end.isNotBlank() && next.system.isNotBlank()
        is AirportRoute.Navaid -> (from is AirportRoute.Details || from == AirportRoute.NearbyNavaids) &&
            next.station.rowId > 0 && next.station.ident.isNotBlank()
    }
    return valid && add(next)
}

/** Leave the last entry to the activity and its caller. */
internal fun MutableList<AirportRoute>.popPage() {
    if (size > 1) removeAt(lastIndex)
}

internal fun AirportRoute.Runway.title() =
    if (id.startsWith('H', ignoreCase = true)) "Helipad $id" else "Runway $id"

internal fun AirportRoute.Ils.title(compact: Boolean): String {
    val type = if (system == "LOCALIZER") "LOC" else system
    return if (compact) "$end $type" else "$type · Runway $end"
}
