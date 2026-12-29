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

package com.nadmm.airports.notams

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Navigation only retains the ID. The visit owns the original text, schedule and geometry. */
@Serializable
internal sealed interface NotamRoute : NavKey {
    @Serializable data object List : NotamRoute
    @Serializable data class Map(val key: String) : NotamRoute
}

internal fun MutableList<NotamRoute>.openMap(key: String?) {
    if (lastOrNull() == NotamRoute.List && !key.isNullOrBlank()) add(NotamRoute.Map(key))
}

internal fun MutableList<NotamRoute>.closeMap() {
    if (size > 1 && last() is NotamRoute.Map) removeAt(lastIndex)
}
