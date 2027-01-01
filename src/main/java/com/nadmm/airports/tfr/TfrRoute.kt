/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import androidx.navigation3.runtime.NavKey
import com.nadmm.airports.ui.navigation.AppDestination
import com.nadmm.airports.ui.navigation.AppDrawerNavigation
import kotlinx.serialization.Serializable

/** The feed owns the notice and its geometry, even for a large, multi-part restriction. */
@Serializable
internal sealed interface TfrRoute : NavKey {
    @Serializable data object Overview : TfrRoute
    @Serializable data class Details(val id: String) : TfrRoute
    @Serializable data object Settings : TfrRoute, AppDestination.Settings
    @Serializable data object ChooseHomeAirport : TfrRoute, AppDestination.ChooseHomeAirport
    @Serializable data object Downloads : TfrRoute, AppDestination.Downloads {
        override val requiresData get() = false
    }
    @Serializable data object About : TfrRoute, AppDestination.About
}

internal val tfrDrawer = AppDrawerNavigation<TfrRoute>(TfrRoute.Settings, TfrRoute.Downloads, TfrRoute.About)

internal fun MutableList<TfrRoute>.openFrom(from: TfrRoute, next: TfrRoute): Boolean {
    if (lastOrNull() != from) return false
    val allowed = when (next) {
        TfrRoute.Overview -> false
        is TfrRoute.Details -> from == TfrRoute.Overview && next.id.isNotBlank()
        TfrRoute.Settings, TfrRoute.Downloads, TfrRoute.About -> from == TfrRoute.Overview
        TfrRoute.ChooseHomeAirport -> from == TfrRoute.Settings
    }
    return allowed && add(next)
}

internal fun MutableList<TfrRoute>.popPage() {
    if (size > 1) removeAt(lastIndex)
}
