/*
 * FlightIntel for Pilots
 *
 * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.wx.metar

import com.nadmm.airports.wx.utils.reportTime
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.hours

/** The selected window ends at download time, even while reading a saved day offline. */
internal class HistoryWindow(history: MetarHistory, hours: Int) {
    val end = history.fetched
    val start = end - hours.hours.inWholeMilliseconds
    val observations = history.observations.filter { it.observationTime in start..end }

    fun selected(key: String?): Metar? =
        observations.firstOrNull { it.historyKey == key } ?: observations.lastOrNull()

    fun coverage(zone: ZoneId): String {
        val clock = reportTime.withZone(zone)
        fun time(metar: Metar) = clock.format(Instant.ofEpochMilli(metar.observationTime))
        val first = observations.firstOrNull() ?: return "No observations"
        val last = observations.last()
        val times = if (first.observationTime == last.observationTime) time(first) else "${time(first)} – ${time(last)}"
        return if (observations.size == 1) "1 report · $times" else "${observations.size} reports · $times"
    }
}

// An unscheduled SPECI can share the minute of a routine report. A correction keeps the selection.
internal val observationOrder = compareBy<Metar>({ it.observationTime }, { it.metarType })
internal val Metar.historyKey: String get() = "$observationTime-$metarType"

internal val Metar.historyType: String
    get() {
        val type = if (metarType == "SPECI") "SPECI" else "METAR"
        return if (MetarFlag.CORRECTED in flags) "Corrected $type" else type
    }
