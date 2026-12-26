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

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val calendarDate = DateTimeFormatter.ofPattern("EEEE, MMM d, uuuu", Locale.US)
private val clockTime = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val datedTime = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)
private val zoneName = DateTimeFormatter.ofPattern("z", Locale.US)

internal data class SunTimeColumn(val title: String, val zone: ZoneId)
internal data class SunTimeRow(val label: String, val times: List<String>, val prominent: Boolean = false)
internal data class NightInfo(val title: String, val rule: String, val status: String, val change: String?)

/** All date markers are relative to the airport date at the top of the table. */
internal class AirportSunDisplay(private val times: AirportSunTimes, now: Instant, localTime: Boolean) {
    val date: String = times.date.format(calendarDate)
    val zone: String = times.zone?.let { zone ->
        // A single offset for the whole airport day can mislabel the events on a clock-change date.
        val start = times.date.atStartOfDay(zone)
        val end = times.date.plusDays(1).atStartOfDay(zone).minusSeconds(1)
        listOf(start, end).distinctBy { it.offset }.joinToString(" → ") {
            val offset = it.offset.id.replace("-", "−").replace("Z", "+00:00")
            "${it.format(zoneName)} (UTC$offset)"
        }
    } ?: "Airport time zone unavailable · UTC only"

    val columns = buildList {
        val local = times.zone?.let { SunTimeColumn("Local", it) }
        if (localTime && local != null) add(local)
        add(SunTimeColumn("UTC", ZoneOffset.UTC))
        if (!localTime && local != null) add(local)
    }
    private val preferred = columns.first().zone

    private fun clock(instant: Instant, zone: ZoneId): String {
        val local = instant.atZone(zone)
        val shift = when (ChronoUnit.DAYS.between(times.date, local.toLocalDate())) {
            -1L -> "⁻¹"
            1L -> "⁺¹"
            else -> ""
        }
        return local.format(clockTime) + shift
    }

    private fun abbreviation(instant: Instant) =
        if (preferred == ZoneOffset.UTC) "UTC" else instant.atZone(preferred).format(zoneName)

    private val noHorizon = if (times.aboveHorizonAtStart) "Continuous daylight" else "Sun below horizon all day"

    val summary: String = with(times.horizon) {
        if (isEmpty()) return@with noHorizon
        val range = size == 2 && first().event == SolarEvent.RISE && last().event == SolarEvent.SET
        val sameZone = abbreviation(first().time) == abbreviation(last().time)
        joinToString(if (range) " – " else " · ") {
            val label = if (range) "" else it.event.label + " "
            val suffix = if (sameZone) "" else " " + abbreviation(it.time)
            label + clock(it.time, preferred) + suffix
        } + if (sameZone) " " + abbreviation(last().time) else ""
    }

    val current = SunTimeRow("Current time", columns.map { clock(now, it.zone) })
    val events = times.today.map { [event, time] ->
        SunTimeRow(event.label, columns.map { clock(time, it.zone) }, event.horizon)
    }
    val notes = buildList {
        val values = current.times + events.flatMap { it.times }
        if (values.any { it.endsWith("⁻¹") }) add("⁻¹ Previous day")
        if (values.any { it.endsWith("⁺¹") }) add("⁺¹ Following day")
        if (times.horizon.isEmpty()) add(noHorizon)
        val missing = SolarEvent.entries.filter { event -> times.today.none { it.event == event } }
        if (times.today.isNotEmpty() && SolarEvent.DAWN in missing && SolarEvent.DUSK in missing) {
            add("No civil dawn or dusk today")
        }
        for (event in missing) {
            if (missing.count { it.horizon == event.horizon } == 1) add("No ${event.label.lowercase()} today")
        }
    }

    private fun change(period: NightPeriod, starts: String): String? {
        val at = period.nextChange ?: return null
        val local = at.atZone(preferred)
        val format = if (local.toLocalDate() == times.date) clockTime else datedTime
        val verb = if (period.active) "Ends" else starts
        return "$verb ${local.format(format)}\u00a0${abbreviation(at)}"
    }

    val logging = times.logging(now).let {
        NightInfo("Flight logging", "14 CFR §1.1", if (it.active) "Night" else "Day", change(it, "Night starts"))
    }

    val passenger = times.passengerWindow(now).let { period ->
        val status = when {
            period == null -> "Unavailable"
            period.active -> "Window active"
            else -> "Outside window"
        }
        NightInfo("Passenger night currency", "14 CFR §61.57(b)", status, period?.let { change(it, "Starts") })
    }
}
