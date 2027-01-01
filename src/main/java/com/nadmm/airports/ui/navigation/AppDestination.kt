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

import com.nadmm.airports.data.DatabaseType

/**
 * Each host serializes its own keys. These interfaces describe the pages they share without
 * putting an airport visit, a station or another navigation stack in a drawer destination.
 */
internal sealed interface AppDestination {
    interface Settings : AppDestination
    interface ChooseHomeAirport : AppDestination
    interface About : AppDestination
    interface Downloads : AppDestination {
        /** Does the page below Downloads need an active catalog before it can resume? */
        val requiresData: Boolean
        val target: DatabaseType? get() = null
        val airport: String? get() = null
    }
}
