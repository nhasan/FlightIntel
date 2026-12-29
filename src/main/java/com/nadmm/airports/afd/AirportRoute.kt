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
import com.nadmm.airports.afd.chart.ChartLayer
import com.nadmm.airports.data.DatabaseType
import com.nadmm.airports.dof.ObstacleOrder
import com.nadmm.airports.ui.navigation.AppDestination
import com.nadmm.airports.ui.navigation.AppDrawerNavigation
import com.nadmm.airports.wx.WeatherOrder
import com.nadmm.airports.wx.WeatherRoute
import com.nadmm.airports.wx.WeatherTab
import kotlinx.serialization.Serializable

/** Save the path through the catalog, never airport records, feeds or device positions. */
@Serializable
internal sealed interface AirportRoute : NavKey {
    @Serializable data object Home : AirportRoute
    @Serializable data object Search : AirportRoute
    @Serializable data object Settings : AirportRoute, AppDestination.Settings
    @Serializable data object ChooseHomeAirport : AirportRoute, AppDestination.ChooseHomeAirport
    @Serializable data class Downloads(
        override val target: DatabaseType? = null, override val airport: String? = null,
    ) : AirportRoute, AppDestination.Downloads {
        override val requiresData get() = true
    }
    @Serializable data object About : AirportRoute, AppDestination.About
    @Serializable data class Nearby(val origin: AirportListOrigin.Fixed?) : AirportRoute
    @Serializable data class SwitchAirport(val site: String, val returnTo: Switchable? = null) : AirportRoute
    @Serializable data class SwitchStation(val picker: WeatherRoute.SwitchStation) : AirportRoute

    @Serializable sealed interface Page : AirportRoute
    /** Pages that can follow the user to a different airport without carrying airport-specific IDs. */
    @Serializable sealed interface Switchable : Page
    @Serializable data class Details(val site: String) : Page
    @Serializable data class Communications(val contacts: Boolean) : Switchable
    @Serializable data object Procedures : Switchable
    /** A switch carries the layer and scale. Only the current entry owns the panned coordinates. */
    @Serializable data class Charts(val layer: ChartLayer = ChartLayer.SECTIONAL, val zoom: Int = 10) : Switchable
    /** Filters are shared preferences. A new airport gets its own center, selection and scroll position. */
    @Serializable data class Obstacles(
        val list: Boolean = false, val order: ObstacleOrder = ObstacleOrder.TALLEST, val zoom: Double? = null,
    ) : Switchable
    /** A key notice jumps once. Switching carries only the instant and its selected preset. */
    @Serializable data class Notams(
        val initialKey: String? = null, val previewMillis: Long? = null, val presetHours: Int? = null,
    ) : Switchable
    @Serializable data object NavaidNotams : Page
    @Serializable data class NotamMap(val key: String) : Page
    /** Switching airports keeps the view and exact preview, never a selection or camera. */
    @Serializable data class NearbyTfrs(
        val map: Boolean = false, val previewMillis: Long? = null, val presetHours: Int? = null,
    ) : Switchable
    @Serializable data class TfrDetails(val id: String) : Page
    @Serializable data class NearbyWeather(
        val map: Boolean = false, val order: WeatherOrder = WeatherOrder.DISTANCE,
    ) : Switchable
    @Serializable data class WeatherStation(val station: WeatherRoute.Station) : Page
    @Serializable data class Runway(val id: String) : Page
    @Serializable data class Ils(val end: String, val system: String) : Page
    @Serializable data object NearbyNavaids : Page
    @Serializable data class Navaid(val station: AirportDestination.Navaid) : Page
}

/** A second visit to the same site via Nearby must have its own store and saved UI state. */
internal data class AirportVisit(val position: Int, val site: String) {
    val key = "airport/$position/$site"
}

internal data class AirportEntry(val position: Int, val route: AirportRoute, val visit: AirportVisit?) {
    val key = if (route is AirportRoute.Details) checkNotNull(visit).key else "${visit?.key ?: "airports"}/$position/$route"
}

/** The list owns its map. A navaid's identity comes from the exact preceding Details entry. */
internal data class NotamEntry(val list: AirportEntry, val station: AirportDestination.Navaid?)

internal fun List<AirportEntry>.notamEntry(): NotamEntry? {
    val list = lastOrNull { it.route is AirportRoute.Notams || it.route == AirportRoute.NavaidNotams } ?: return null
    val station = (getOrNull(list.position - 1)?.route as? AirportRoute.Navaid)?.station
    return NotamEntry(list, station)
}

/** Resolve ownership before a transition, while the outgoing entry still has its parent. */
internal fun List<AirportRoute>.airportEntries(): List<AirportEntry> {
    var visit: AirportVisit? = null
    return mapIndexed { index, route ->
        if (route is AirportRoute.Details) visit = AirportVisit(index, route.site)
        AirportEntry(index, route, visit)
    }
}

internal val airportDrawer = AppDrawerNavigation<AirportRoute>(
    AirportRoute.Settings, AirportRoute.Downloads(), AirportRoute.About,
)

/** Reject double taps and callbacks from the outgoing page during a transition. */
internal fun MutableList<AirportRoute>.openFrom(from: AirportRoute, next: AirportRoute): Boolean {
    if (lastOrNull() != from || from is AirportRoute.Details && from.site.isBlank()) return false
    val valid = when (next) {
        AirportRoute.Home -> false
        AirportRoute.About -> from == AirportRoute.Home
        AirportRoute.Settings -> from == AirportRoute.Home || from is AirportRoute.Details
        AirportRoute.ChooseHomeAirport -> from == AirportRoute.Settings
        is AirportRoute.Downloads -> when (next.target) {
            null -> from == AirportRoute.Home && next.airport == null
            DatabaseType.PROCEDURES -> from is AirportRoute.Details || from == AirportRoute.Procedures
            DatabaseType.SUPPLEMENT -> from is AirportRoute.Details
            DatabaseType.OBSTACLES -> from is AirportRoute.Obstacles
            else -> false
        }
        AirportRoute.Search -> from == AirportRoute.Home || from is AirportRoute.Nearby
        is AirportRoute.Nearby -> from is AirportRoute.Details &&
            (next.origin == null || next.origin.siteNumber == from.site)
        is AirportRoute.Details -> next.site.isNotBlank() &&
            (from == AirportRoute.Home || from == AirportRoute.Search ||
                from is AirportRoute.Nearby && from.origin != null && from.origin.siteNumber != next.site)
        is AirportRoute.Notams -> (from is AirportRoute.Details || from is AirportRoute.Ils) &&
            (next.initialKey == null || from is AirportRoute.Details && next.initialKey.isNotBlank()) &&
            next.previewMillis == null && next.presetHours == null
        AirportRoute.NavaidNotams -> from is AirportRoute.Navaid && from.station.type.isNotBlank()
        is AirportRoute.NotamMap -> (from is AirportRoute.Notams || from == AirportRoute.NavaidNotams) &&
            next.key.isNotBlank()
        is AirportRoute.NearbyTfrs -> from is AirportRoute.Details && next == AirportRoute.NearbyTfrs()
        is AirportRoute.TfrDetails -> from is AirportRoute.NearbyTfrs && next.id.isNotBlank()
        is AirportRoute.NearbyWeather -> from is AirportRoute.Details && next == AirportRoute.NearbyWeather()
        is AirportRoute.WeatherStation -> (from is AirportRoute.Details || from is AirportRoute.NearbyWeather) &&
            next.station.id.isNotBlank() && next.station.initialTab == WeatherTab.METAR
        is AirportRoute.SwitchStation -> from is AirportRoute.WeatherStation && next.picker.matches(from.station)
        is AirportRoute.SwitchAirport -> from is AirportRoute.Page && next.site.isNotBlank() &&
            when (from) {
                is AirportRoute.Communications -> next.returnTo is AirportRoute.Communications
                is AirportRoute.Charts -> next.returnTo is AirportRoute.Charts
                is AirportRoute.Obstacles -> next.returnTo is AirportRoute.Obstacles
                is AirportRoute.Notams -> next.returnTo is AirportRoute.Notams && next.returnTo.initialKey == null
                is AirportRoute.NearbyTfrs -> next.returnTo is AirportRoute.NearbyTfrs
                is AirportRoute.NearbyWeather -> next.returnTo is AirportRoute.NearbyWeather
                AirportRoute.NavaidNotams, is AirportRoute.NotamMap, is AirportRoute.TfrDetails,
                is AirportRoute.WeatherStation -> false
                AirportRoute.Procedures -> next.returnTo == AirportRoute.Procedures
                else -> next.returnTo == null
            } &&
            lastOrNull { it is AirportRoute.Details } == AirportRoute.Details(next.site)
        is AirportRoute.Switchable, AirportRoute.NearbyNavaids -> from is AirportRoute.Details
        is AirportRoute.Runway -> from is AirportRoute.Details && next.id.isNotBlank()
        is AirportRoute.Ils -> from is AirportRoute.Runway && next.end.isNotBlank() && next.system.isNotBlank()
        is AirportRoute.Navaid -> (from is AirportRoute.Details || from == AirportRoute.NearbyNavaids) &&
            next.station.rowId > 0 && next.station.ident.isNotBlank()
    }
    return valid && add(next)
}

/** Searching explores a new airport. Switching replaces only the innermost visit and its children. */
internal fun MutableList<AirportRoute>.chooseAirport(from: AirportRoute, site: String) {
    if (lastOrNull() != from || site.isBlank()) return
    val next = AirportRoute.Details(site)
    if (from !is AirportRoute.SwitchAirport) {
        openFrom(from, next)
        return
    }
    val start = indexOfLast { it is AirportRoute.Details }
    if (start < 0 || this[start] != AirportRoute.Details(from.site)) return
    if (from.site == site) {
        popPage()
        return
    }
    while (lastIndex > start) removeAt(lastIndex)
    this[start] = next
    from.returnTo?.let { add(it) }
}

/** A weather station can change without changing the airport or the map card that opened it. */
internal fun MutableList<AirportRoute>.chooseWeatherStation(from: AirportRoute.SwitchStation, id: String) {
    if (lastOrNull() != from) return
    val previous = getOrNull(lastIndex - 1) as? AirportRoute.WeatherStation ?: return
    val selected = from.picker.selection(previous.station, id) ?: return
    if (selected != previous.station) this[lastIndex - 1] = AirportRoute.WeatherStation(selected)
    removeAt(lastIndex)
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
