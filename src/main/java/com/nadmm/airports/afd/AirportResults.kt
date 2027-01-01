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

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

internal enum class AirportFilter(val label: String) {
    PUBLIC("Public"), TOWERED("Towered"), FUEL("Fuel");

    fun matches(airport: AirportListDataModel) = when (this) {
        PUBLIC -> airport.use == "PU"
        TOWERED -> airport.tower == "Y"
        FUEL -> airport.fuels.isNotEmpty()
    }
}

internal enum class AirportOrder(val label: String) {
    RELEVANCE("Relevance"), DISTANCE("Nearest first"), NAME("Airport name"), CODE("Identifier"), LONGEST_RUNWAY("Longest runway");

    fun arrange(rows: List<AirportListDataModel>): List<AirportListDataModel> {
        val name = compareBy<AirportListDataModel, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
            .thenBy { it.code }
        val comparator = when (this) {
            RELEVANCE -> return rows // Filtering preserves the database's match order.
            DISTANCE -> compareBy<AirportListDataModel> { it.distance ?: Float.MAX_VALUE }.then(name)
            NAME -> name
            CODE -> compareBy<AirportListDataModel> { it.code }.then(name)
            LONGEST_RUNWAY -> compareByDescending<AirportListDataModel> { it.longestRunway?.lengthFeet }.then(name)
        }
        return rows.sortedWith(comparator)
    }
}

@Parcelize
internal data class AirportOptions(
    val order: AirportOrder,
    val filters: Set<AirportFilter> = emptySet(),
) : Parcelable {
    fun toggle(filter: AirportFilter) =
        copy(filters = if (filter in filters) filters - filter else filters + filter)
}

internal class AirportResults(
    airports: List<AirportListDataModel>, val options: AirportOptions, referenceSite: String? = null,
) {
    val total: Int
    val visible: List<AirportListDataModel>
    val mapRows: List<AirportListDataModel>

    init {
        // Only the exact site is the reference. A neighbor can share its coordinates or identifier.
        val reference = referenceSite?.let { site -> airports.firstOrNull { it.siteNumber == site } }
        val neighbors = if (reference == null) airports else airports.filterNot { it.siteNumber == referenceSite }
        total = neighbors.size
        visible = options.order.arrange(neighbors.filter { row -> options.filters.all { it.matches(row) } })
        mapRows = if (reference == null) visible else visible + reference.copy(
            distance = null, bearing = null, isSearchOrigin = true,
        )
    }

    val countLabel: String
        get() {
            val count = if (visible.size == total) "$total" else "${visible.size} of $total"
            return if (total == 1) "$count airport" else "$count airports"
        }
}
