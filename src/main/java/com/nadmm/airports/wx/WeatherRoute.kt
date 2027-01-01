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

package com.nadmm.airports.wx

import androidx.navigation3.runtime.NavKey
import com.nadmm.airports.ui.navigation.AppDestination
import com.nadmm.airports.ui.navigation.AppDrawerNavigation
import kotlinx.serialization.Serializable

@Serializable
internal enum class WeatherTab(val label: String, val stationReport: Boolean = true) {
    METAR("METAR"), TAF("TAF"), PIREP("PIREP"), WINDS_ALOFT("Winds Aloft"),
    GFA("GFA", false), SIGMETS("SIGMETs", false), PROG_CHARTS("Prog Charts", false), ICING("Icing", false),
}

/** Only catalog identifiers, fixed origins and the starting report belong on the back stack. */
@Serializable
internal sealed interface WeatherRoute : NavKey {
    @Serializable data object Home : WeatherRoute
    @Serializable data object Settings : WeatherRoute, AppDestination.Settings
    @Serializable data object ChooseHomeAirport : WeatherRoute, AppDestination.ChooseHomeAirport
    @Serializable data object Downloads : WeatherRoute, AppDestination.Downloads {
        override val requiresData get() = true
    }
    @Serializable data object About : WeatherRoute, AppDestination.About
    @Serializable data class Nearby(val origin: WeatherOrigin.Fixed?) : WeatherRoute
    @Serializable data object Search : WeatherRoute
    @Serializable data class Station(val id: String, val initialTab: WeatherTab = WeatherTab.METAR) : WeatherRoute
    @Serializable data class SwitchStation(val current: String, val tab: WeatherTab) : WeatherRoute {
        fun matches(station: Station) = current.isNotBlank() && current == station.id && tab.stationReport

        /** Both navigation hosts replace just the station, leaving the original caller below it. */
        fun selection(station: Station, id: String): Station? = when {
            id.isBlank() || !matches(station) -> null
            station.id == id -> station
            else -> Station(id, tab)
        }
    }
}

internal val weatherDrawer = AppDrawerNavigation<WeatherRoute>(
    WeatherRoute.Settings, WeatherRoute.Downloads, WeatherRoute.About,
)

internal fun MutableList<WeatherRoute>.openFrom(from: WeatherRoute, next: WeatherRoute): Boolean {
    if (lastOrNull() != from) return false
    val allowed = when (next) {
        WeatherRoute.Home -> false
        WeatherRoute.Search, WeatherRoute.Settings, WeatherRoute.Downloads, WeatherRoute.About -> from == WeatherRoute.Home
        WeatherRoute.ChooseHomeAirport -> from == WeatherRoute.Settings
        is WeatherRoute.Nearby -> from == WeatherRoute.Search && next.origin?.isStation != false
        is WeatherRoute.SwitchStation -> from is WeatherRoute.Station && next.matches(from)
        is WeatherRoute.Station -> next.id.isNotBlank() && next.initialTab == WeatherTab.METAR &&
            (from == WeatherRoute.Home || from == WeatherRoute.Search || from is WeatherRoute.Nearby && from.origin != null)
    }
    return allowed && add(next)
}

/** Switching replaces the report entry. Ordinary search results stay below it for Back. */
internal fun MutableList<WeatherRoute>.chooseStation(from: WeatherRoute, id: String) {
    if (id.isBlank() || lastOrNull() != from) return
    if (from !is WeatherRoute.SwitchStation) {
        openFrom(from, WeatherRoute.Station(id))
        return
    }
    val previous = getOrNull(lastIndex - 1) as? WeatherRoute.Station ?: return
    val selected = from.selection(previous, id) ?: return
    if (selected != previous) this[lastIndex - 1] = selected
    removeAt(lastIndex)
}

internal fun MutableList<WeatherRoute>.popPage() {
    if (size > 1) removeAt(lastIndex)
}
