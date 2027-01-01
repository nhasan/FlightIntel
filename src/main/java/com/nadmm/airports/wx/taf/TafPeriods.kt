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

package com.nadmm.airports.wx.taf

import com.nadmm.airports.wx.FlightCategory
import com.nadmm.airports.wx.utils.WxUtils
import com.nadmm.airports.wx.utils.reported

internal data class TafGroup(
    val index: Int,
    val label: String,
    val category: FlightCategory,
    val becoming: Long?,
)

/** A time slice shared by the timeline and cards. FM and BECMG can start together. */
internal data class TafPeriod(
    val from: Long,
    val to: Long,
    val groups: List<TafGroup>,
    val conditional: Boolean,
    val probability: Int?,
) {
    val index get() = groups.last().index
    val category get() = groups.last().category
    val id = "$index-$from"
    fun contains(now: Long) = now in from..<to
}

private val Forecast.chance get() = probability.takeIf { it in 1..100 }
    ?: changeIndicator?.removePrefix("PROB")?.toIntOrNull()?.takeIf { it in 1..100 }

private val Forecast.conditional get() = chance != null ||
    !(changeIndicator.isNullOrEmpty() || changeIndicator == "FM" || changeIndicator == "BECMG")

private fun Forecast.periodLabel(): String = when (changeIndicator) {
    "FM" -> "From"
    "BECMG" -> "Becoming (BECMG)"
    "TEMPO" -> chance?.let { "Temporary (TEMPO) · $it%" } ?: "Temporary (TEMPO)"
    else -> chance?.let { "$it% probability" } ?: changeIndicator.orEmpty().ifBlank { "Prevailing" }
}

/** Only these two readings carry over for category calculations. Never mutate a published group. */
private data class Conditions(val visibility: Float?, val ceiling: Int?) {
    val category: FlightCategory get() {
        if (ceiling == null || visibility == null) return FlightCategory.UNKNOWN
        return FlightCategory.of(WxUtils.computeFlightCategory(ceiling, visibility))
    }
}

private fun Forecast.conditions(previous: Conditions?): Conditions {
    val visibility = visibilitySM.takeIf { it.reported && it >= 0 } ?: previous?.visibility
    val layers = skyConditions.filter { it.skyCover != "SKM" }
    val ceiling = when {
        vertVisibilityFeet in 0 until Int.MAX_VALUE -> vertVisibilityFeet
        layers.isEmpty() -> previous?.ceiling
        else -> WxUtils.getCeiling(layers).cloudBaseAGL.takeIf { it in 1 until Int.MAX_VALUE }
    }
    return Conditions(visibility, ceiling)
}

internal fun Taf.periods(): List<TafPeriod> {
    if (cancelled) return emptyList()
    val ordered = forecasts.withIndex().filter { [_, group] ->
        group.timeFrom < validTimeTo && group.timeTo > validTimeFrom && group.timeTo > group.timeFrom
    }.sortedBy { it.value.timeFrom }
    val [changes, prevailing] = ordered.partition { it.value.conditional }
    val periods = mutableListOf<TafPeriod>()

    fun IndexedValue<Forecast>.group(conditions: Conditions) = with(value) {
        TafGroup(
            index, periodLabel(), conditions.category,
            timeBecoming.takeIf { changeIndicator == "BECMG" && it > timeFrom && it <= validTimeTo },
        )
    }

    // Clip the prevailing track at each new start. Keep simultaneous groups in
    // published order on one card so the initial conditions survive a transition.
    val starts = prevailing.groupBy { it.value.timeFrom }.values.toList()
    var previous = Conditions(visibility = null, ceiling = null)
    var previousEnd = 0L
    val bases = mutableMapOf<Long, Conditions>()
    for ([position, simultaneous] in starts.withIndex()) {
        val groups = simultaneous.map { entry ->
            val forecast = entry.value
            val inherited = previous.takeIf { forecast.changeIndicator == "BECMG" && previousEnd >= forecast.timeFrom }
            val conditions = forecast.conditions(inherited)
            previous = conditions
            previousEnd = forecast.timeTo
            entry.group(conditions)
        }
        val from = maxOf(validTimeFrom, simultaneous.first().value.timeFrom)
        val next = starts.getOrNull(position + 1)?.first()?.value?.timeFrom ?: validTimeTo
        val to = minOf(validTimeTo, previousEnd, next)
        if (from >= to) continue
        bases[from] = previous
        periods += TafPeriod(from, to, groups, conditional = false, probability = null)
    }

    // Split an overlay at a prevailing change so each portion inherits from
    // the forecast actually in force, never from an adjacent TEMPO or PROB.
    val spans = periods.toList()
    for (change in changes) {
        val forecast = change.value
        val from = maxOf(validTimeFrom, forecast.timeFrom)
        val to = minOf(validTimeTo, forecast.timeTo)
        val boundaries = spans.flatMap { listOf(it.from, it.to) }.filter { it > from && it < to }
        for ([start, end] in (listOf(from) + boundaries.distinct() + to).zipWithNext()) {
            val base = spans.firstOrNull { it.contains(start) }
            val group = change.group(forecast.conditions(base?.let { bases[it.from] }))
            // Preserve the original window across wind-only changes.
            val last = periods.lastOrNull()
            if (last != null && last.index == change.index && last.to == start && last.category == group.category) {
                periods[periods.lastIndex] = last.copy(to = end)
            } else {
                periods += TafPeriod(start, end, listOf(group), conditional = true, probability = forecast.chance)
            }
        }
    }
    return periods.sortedWith(compareBy<TafPeriod> { it.from }.thenBy { it.conditional })
}

/** Keep simultaneous conditional windows on separate rows of the same time scale. */
internal fun List<TafPeriod>.timelineTracks(): List<List<TafPeriod>> {
    val tracks = mutableListOf<MutableList<TafPeriod>>()
    val [changes, prevailing] = partition { it.conditional }
    for (period in changes) {
        val row = tracks.firstOrNull { it.last().to <= period.from }
            ?: mutableListOf<TafPeriod>().also { tracks.add(it) }
        row.add(period)
    }
    return listOf(prevailing) + tracks
}
