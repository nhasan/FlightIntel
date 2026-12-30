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

package com.nadmm.airports.ui.navigation

import androidx.navigation3.runtime.NavKey
import com.nadmm.airports.data.DatabaseType
import kotlinx.serialization.Serializable

/** One feature page per activity, with temporary app destinations above it. */
@Serializable
internal sealed interface SingleScreenRoute : NavKey {
    @Serializable data object Home : SingleScreenRoute
    @Serializable data object Settings : SingleScreenRoute, AppDestination.Settings
    @Serializable data object ChooseHomeAirport : SingleScreenRoute, AppDestination.ChooseHomeAirport
    @Serializable data object About : SingleScreenRoute, AppDestination.About
    @Serializable data class Downloads(
        override val requiresData: Boolean, override val target: DatabaseType? = null,
    ) : SingleScreenRoute, AppDestination.Downloads
}

/** The drawer opens the full inventory. An inline repair highlights the caller's own database. */
internal class SingleScreenNavigation(database: DatabaseType?) {
    private val inventory = SingleScreenRoute.Downloads(requiresData = database != null)
    val downloads = inventory.copy(target = database)
    val drawer = AppDrawerNavigation<SingleScreenRoute>(SingleScreenRoute.Settings, inventory, SingleScreenRoute.About)
}

internal fun MutableList<SingleScreenRoute>.openFrom(from: SingleScreenRoute, next: SingleScreenRoute): Boolean {
    if (lastOrNull() != from) return false
    val allowed = when (next) {
        SingleScreenRoute.Home -> false
        SingleScreenRoute.ChooseHomeAirport -> from == SingleScreenRoute.Settings
        SingleScreenRoute.Settings, SingleScreenRoute.About, is SingleScreenRoute.Downloads ->
            from == SingleScreenRoute.Home
    }
    return allowed && add(next)
}

internal fun MutableList<SingleScreenRoute>.popPage() {
    if (size > 1) removeAt(lastIndex)
}
