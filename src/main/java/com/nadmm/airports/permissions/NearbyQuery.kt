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

package com.nadmm.airports.permissions

internal const val FACILITY_REFRESH_METERS = 500f

/** Measure cumulative movement from the last query. A radius change also moves the anchor. */
internal class NearbyQuery<T : Any>(
    private val thresholdMeters: Float = FACILITY_REFRESH_METERS, private val distanceMeters: (T, T) -> Float,
) {
    var origin: T? = null
        private set
    private var radiusNm: Int? = null

    fun update(position: T, radius: Int? = null): Boolean {
        val previous = origin
        if (previous != null && radius == radiusNm && distanceMeters(position, previous) <= thresholdMeters) {
            return false
        }
        origin = position
        radiusNm = radius
        return true
    }

    fun clear() {
        origin = null
        radiusNm = null
    }
}
