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

import com.nadmm.airports.wx.metar.StationReport
import kotlinx.serialization.Serializable
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException

internal enum class ReportStatus(val failure: String? = null) {
    AVAILABLE, NOT_FETCHED, UNAVAILABLE,
    OFFLINE("No internet connection."), TIMEOUT("Weather request timed out."), FAILED("Refresh failed.");

    companion object {
        fun failure(error: Exception) = when (error) {
            is NoRouteToHostException -> OFFLINE
            is SocketTimeoutException -> TIMEOUT
            else -> FAILED
        }
    }
}

/** The count is for the selected source, including stations with no report or outside the map view. */
internal fun weatherSubtitle(count: Int?, originId: String?, fixedRadius: Int?): String {
    val stations = count?.let { if (it == 1) "1 station" else "$it stations" }
    if (fixedRadius == null) return stations.orEmpty()
    val code = originId?.takeIf { it.isNotBlank() }
    return listOfNotNull(stations, code, "$fixedRadius NM").joinToString(" · ")
}

/** The airport is already in the title. Never show zero while the catalog is loading. */
internal fun nearbyWeatherSubtitle(count: Int?, radius: Int) = when (count) {
    null -> "Within $radius NM"
    1 -> "1 station within $radius NM"
    else -> "$count stations within $radius NM"
}

/** Sort reported categories from most restrictive to least, then stations without a category. */
internal enum class FlightCategory(val label: String) {
    LIFR("LIFR"), IFR("IFR"), MVFR("MVFR"), VFR("VFR"), UNKNOWN("Unknown");

    companion object {
        fun of(code: String?) = entries.firstOrNull { it.name == code } ?: UNKNOWN
    }
}

@Serializable
internal enum class WeatherOrder(val label: String) {
    DISTANCE("Nearest first"), NAME("Station name"), CATEGORY("Flight category"), LATEST("Latest observation");

    fun arrange(rows: List<WeatherRow>): List<WeatherRow> {
        val name = compareBy<WeatherRow, String>(String.CASE_INSENSITIVE_ORDER) { it.station.name }
            .thenBy { it.station.id }
        val nearest = compareBy<WeatherRow> { it.station.distance ?: Float.MAX_VALUE }
            .thenByDescending { it.station.isSearchOrigin }.then(name)
        val comparator = when (this) {
            DISTANCE -> nearest
            NAME -> name
            CATEGORY -> compareBy<WeatherRow> { it.category }.then(nearest)
            LATEST -> compareByDescending<WeatherRow> { it.observedAt }.then(name)
        }
        return rows.sortedWith(comparator)
    }
}

internal data class WeatherRow(val station: WeatherStation, val report: StationReport?) {
    val category = FlightCategory.of(report?.metar?.flightCategory)
    val observedAt = report?.metar?.observationTime?.takeIf { it > 0 }
}

internal class WeatherResults(
    stations: List<WeatherStation>, reports: Map<String, StationReport>, selected: WeatherOrder,
) {
    // Keep the refresh request stable when sorting or receiving observations.
    val ids = stations.map { it.id }
    val hasDistance = stations.any { it.distance != null }
    val order = if (!hasDistance && selected == WeatherOrder.DISTANCE) WeatherOrder.NAME else selected
    val rows = order.arrange(stations.map { WeatherRow(it, reports[it.id]) })
    val failure = rows.firstNotNullOfOrNull { it.report?.status?.failure }
    val failed get() = failure != null
    val hasSaved = rows.any { it.report?.saved == true }
}
