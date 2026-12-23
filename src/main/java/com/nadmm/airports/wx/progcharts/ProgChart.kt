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

package com.nadmm.airports.wx.progcharts

import com.nadmm.airports.wx.chart.ChartProduct
import com.nadmm.airports.wx.chart.WeatherChart
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Serializable
internal data class ProgPeriod(val hour: Int, val validSeconds: Long) {
    val analysis get() = hour == 0
    val fileName get() = if (analysis) "F000_wpc_sfc.gif" else "F${hour.toString().padStart(3, '0')}_wpc_prog.gif"

    // AWC reuses its filenames across cycles. An analysis and a forecast can also share a valid time.
    val cacheName get() = if (analysis) "analysis_$validSeconds.gif" else "forecast_$validSeconds.gif"
}

@Serializable
internal data class ProgSchedule(val periods: List<ProgPeriod>, val fetched: Long) {
    init {
        require(fetched > 0 && periods.size >= 2 && periods.first().analysis)
        require(periods.all { it.hour in 0..999 && it.validSeconds in 1..MAX_VALID_SECONDS })
        require(periods.zipWithNext().all { [a, b] -> a.hour < b.hour && a.validSeconds < b.validSeconds })
    }

    fun select(forecast: Long?): ProgChart {
        val index = periods.indexOfFirst { !it.analysis && it.validSeconds == forecast }
        return ProgChart(this, index.coerceAtLeast(0))
    }

    companion object {
        // Reject millisecond epochs and timestamps outside the four-digit calendar.
        private const val MAX_VALID_SECONDS = 253_402_300_799L
        private val queryTime = DateTimeFormatter.ofPattern("yyyyMMddHHmm", Locale.US).withZone(ZoneId.of("UTC"))

        fun query(now: Long) = "date=${queryTime.format(Instant.ofEpochMilli(now))}"

        fun parse(json: String, fetched: Long): ProgSchedule {
            val entries = Json.parseToJsonElement(json).jsonObject.getValue("prog").jsonArray
            // "fore" selects the GIF. "fhr" belongs to the model run and can be different.
            // Use the published valid instant even when it isn't analysis time + fore.
            val periods = entries.map {
                val entry = it.jsonObject
                ProgPeriod(entry.getValue("fore").jsonPrimitive.int, entry.getValue("vsecs").jsonPrimitive.long)
            }
            return ProgSchedule(periods, fetched)
        }
    }
}

internal data class ProgChart(val schedule: ProgSchedule, val index: Int = 0) : WeatherChart {
    val period get() = schedule.periods[index]
    val forecast get() = period.validSeconds.takeUnless { period.analysis }
    override val product get() = ChartProduct.PROG
    override val fileName get() = period.fileName
    override val cacheName get() = period.cacheName
    override val description get() = if (period.analysis) "Surface analysis" else "Surface forecast"

    fun step(delta: Int) = (index + delta).takeIf { it in schedule.periods.indices }?.let { copy(index = it) }
}

internal class ProgChartTimes(schedule: ProgSchedule, zone: ZoneId) {
    private val times = schedule.periods.map { Instant.ofEpochSecond(it.validSeconds).atZone(zone) }
    private val byDay = times.indices.drop(1).groupBy { times[it].toLocalDate() }
    val days = byDay.keys.toList()

    fun day(index: Int) = if (index == 0) null else times[index].toLocalDate()
    fun periods(date: LocalDate?) = byDay[date].orEmpty()
    fun dateLabel(date: LocalDate): String = dayFormat.format(date)
    fun validLabel(index: Int): String = validFormat.format(times[index])

    fun timeLabel(index: Int): String {
        val time = times[index]
        val repeated = periods(day(index)).any { it != index && times[it].toLocalTime() == time.toLocalTime() }
        return (if (repeated) timeWithZone else timeFormat).format(time)
    }

    private companion object {
        val dayFormat = DateTimeFormatter.ofPattern("EEE d", Locale.US)
        val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
        val timeWithZone = DateTimeFormatter.ofPattern("HH:mm z", Locale.US)
        val validFormat = DateTimeFormatter.ofPattern("EEE, MMM d · HH:mm z", Locale.US)
    }
}
