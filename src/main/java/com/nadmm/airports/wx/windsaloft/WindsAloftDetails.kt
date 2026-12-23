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

package com.nadmm.airports.wx.windsaloft

import com.nadmm.airports.wx.utils.reportTime
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val forecastDate = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val forecastTime = DateTimeFormatter.ofPattern("HH:mm z", Locale.US)

internal fun windsForecastTitle(id: String, name: String?): String =
    if (name.isNullOrBlank() || name.equals(id, ignoreCase = true)) "Forecast for $id"
    else "$name ($id)"

internal class WindsAloftDetails(winds: WindsAloft, hour: Long, zone: ZoneId) {
    private val byOffset = winds.forecasts.associateBy { it.hoursAhead }
    val fetched = reportTime.format(Instant.ofEpochMilli(winds.fetchTime).atZone(zone))
    val periods = WindsAloftBuilder.HOURS_AHEAD.map { offset ->
        val forecast = byOffset[offset]
        val valid = forecast?.timeMillis ?: (forecastHour(winds.fetchTime) + offset * forecastHourMillis)
        val time = Instant.ofEpochMilli(valid).atZone(zone)
        // A saved forecast can be several hours old. Its first column needn't be "Now".
        val difference = (valid - hour) / forecastHourMillis
        val label = when {
            difference == 0L -> "Now"
            difference > 0 -> "+${difference}h"
            else -> "−${-difference}h"
        }
        WindsPeriod(offset, label, forecastDate.format(time), forecastTime.format(time), forecast != null)
    }

    val levels = WindsAloftBuilder.ALTITUDES_FT.mapIndexed { index, altitude ->
        val readings = periods.map { period ->
            WindsReading(byOffset[period.offset]?.rows?.get(index))
        }
        WindsLevel(altitude, "%,d ft".format(Locale.US, altitude), readings)
    }

    fun selectedIndex(offset: Int): Int {
        val selected = periods.indexOfFirst { it.offset == offset && it.available }
        return if (selected >= 0) selected else periods.indexOfFirst { it.available }
    }
}

internal data class WindsPeriod(
    val offset: Int, val label: String, val date: String, val time: String, val available: Boolean,
) {
    val timestamp = "$date, $time"
}

internal data class WindsLevel(val altitude: Int, val label: String, val readings: List<WindsReading>) {
    val hasValues = readings.any { it.available }
}

internal class WindsReading(row: WindsAloftRow?) {
    val variable = row?.hasWind == true && row.lightAndVariable
    val barb = if (row != null && row.hasWind && !variable && row.directionDeg != null && row.speedKt != null) {
        WindBarb(row.directionDeg, row.speedKt)
    } else null
    val available = variable || barb != null || row?.temperatureC != null
    val direction = barb?.let { "%03d°".format(Locale.US, it.degrees) } ?: "—"
    val speed = barb?.let { "${it.knots} kt" } ?: "—"
    val wind = when {
        variable -> "Light and variable"
        barb != null -> "$direction $speed"
        else -> "—"
    }
    val temperature = when (val value = row?.temperatureC) {
        null -> "—"
        0 -> "0°C"
        else -> if (value > 0) "+$value°C" else "−${-value}°C"
    }
}

/** The label keeps the exact speed. Only the symbol is rounded to the nearest 5 kt. */
internal class WindBarb(val degrees: Int, val knots: Int) {
    private val units = ((knots + 2L) / 5).toInt()
    val pennants = units / 10
    val fullBarbs = units % 10 / 2
    val halfBarb = units % 2 == 1
}
