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
import kotlinx.serialization.Serializable

/** The feed owns the notice and its geometry, even for a large, multi-part restriction. */
@Serializable
internal sealed interface TfrRoute : NavKey {
    @Serializable data object Overview : TfrRoute
    @Serializable data class Details(val id: String) : TfrRoute
}

internal fun MutableList<TfrRoute>.openNotice(id: String?) {
    if (lastOrNull() == TfrRoute.Overview && !id.isNullOrBlank()) add(TfrRoute.Details(id))
}

internal fun MutableList<TfrRoute>.closeNotice() {
    if (size > 1 && last() is TfrRoute.Details) removeAt(lastIndex)
}
