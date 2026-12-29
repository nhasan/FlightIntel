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

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull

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

/** Airports and Weather share a movement threshold and use the same active NAS database. */
internal class FacilityQueries<T : Any>(revision: Long, distanceMeters: (T, T) -> Float) {
    private val nearby = NearbyQuery(distanceMeters = distanceMeters)
    private val catalog = MutableStateFlow(revision)
    private val location = MutableStateFlow<T?>(null)

    fun favorites(ids: Flow<Set<String>?>) = combine(ids.filterNotNull(), location, catalog) { keys, origin, _ ->
        keys to origin
    }

    /** Refresh Favorites even without location. Only query Nearby with a new or revalidated fix. */
    fun resume(revision: Long) {
        if (catalog.value == revision) return
        nearby.clear()
        catalog.value = revision
    }

    fun update(position: T, radius: Int): Boolean {
        if (!nearby.update(position, radius)) return false
        location.value = position
        return true
    }

    fun clear() {
        nearby.clear()
        location.value = null
    }
}
