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

internal enum class AirportField(val label: String) {
    USE("Use"), TOWER("Tower"), FUEL("Fuel")
}

internal enum class AirportFilter(val field: AirportField, val label: String) {
    PUBLIC(AirportField.USE, "Public"),
    PRIVATE(AirportField.USE, "Private"),
    TOWERED(AirportField.TOWER, "Towered"),
    NON_TOWERED(AirportField.TOWER, "Non-towered"),
    AVGAS(AirportField.FUEL, "100LL"),
    JET_A(AirportField.FUEL, "Jet A");

    fun matches(airport: AirportListDataModel) = when (this) {
        PUBLIC -> airport.use == "PU"
        PRIVATE -> airport.use == "PR"
        TOWERED -> airport.tower == "Y"
        NON_TOWERED -> airport.tower == "N"
        AVGAS -> "100LL" in airport.fuels
        JET_A -> airport.fuels.any { it == "JET-A" || it == "JET-A+" }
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

internal data class AirportOptions(
    val order: AirportOrder,
    val filters: Map<AirportField, AirportFilter> = emptyMap(),
) {
    fun choose(field: AirportField, value: AirportFilter?) =
        copy(filters = if (value == null) filters - field else filters + (field to value))
}

internal data class AirportChoice(val value: AirportFilter?, val count: Int)

/** Each menu shows how many airports a choice would leave with the other filters applied. */
internal class AirportResults(airports: List<AirportListDataModel>, val options: AirportOptions) {
    val total = airports.size
    val visible = options.order.arrange(airports.filter { row ->
        options.filters.values.all { it.matches(row) }
    })
    val countLabel: String
        get() {
            val count = if (visible.size == total) "$total" else "${visible.size} of $total"
            return if (total == 1) "$count airport" else "$count airports"
        }
    val choices = AirportField.entries.associateWith { field ->
        val others = (options.filters - field).values
        val candidates = if (others.isEmpty()) airports else airports.filter { row ->
            others.all { it.matches(row) }
        }
        buildList {
            add(AirportChoice(null, candidates.size))
            for (filter in AirportFilter.entries) {
                if (filter.field == field) add(AirportChoice(filter, candidates.count(filter::matches)))
            }
        }
    }
}
