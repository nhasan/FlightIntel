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

import com.nadmm.airports.afd.communications.seasonDate
import java.time.DayOfWeek
import java.time.Month

internal data class AttendanceSchedule(val period: String?, val hours: String)

internal class AirportAttendance(published: List<String>?, val remarks: List<String>) {
    val schedules = published.orEmpty().map(::attendanceSchedule)
    val summary = when {
        published == null -> "Unavailable"
        schedules.isEmpty() && remarks.isEmpty() -> "Not listed"
        else -> schedules.singleOrNull()?.takeIf { it.period == null }?.hours
    }
}

/** An ATT record is a status, or months/days/hours. Slashes can also occur inside free text. */
internal fun attendanceSchedule(published: String): AttendanceSchedule {
    fun standalone(value: String = published) = AttendanceSchedule(null, value)
    val parts = published.split('/').map(String::trim)
    if (parts.size != 3) return standalone(attendanceStatus(published) ?: published)

    val [months, days, hours] = parts
    if (months == "ALL" && days == "ALL" && hours == "ALL") return standalone("24 hours daily")
    // A status may be repeated in every field, or published by itself with empty fields.
    val statusOnly = parts.filter(String::isNotEmpty).distinct().singleOrNull()?.let(::attendanceStatus)
    if (statusOnly != null) return standalone(statusOnly)
    val season = when (months) {
        "ALL" -> ""
        "SUMMER" -> "Summer"
        "WINTER" -> "Winter"
        else -> periodLabel(months) { seasonDate(monthCodes[it] ?: it) } ?: return standalone()
    }
    if (days == hours || days.isEmpty() || hours.isEmpty()) {
        val status = attendanceStatus(days.ifEmpty { hours })
        if (status != null) return AttendanceSchedule(season.ifEmpty { null }, status)
    }
    if (hours.isEmpty()) return standalone()
    val weekdays = when (days) {
        "ALL", "DAILY", "7 DAYS A WEEK" -> "Daily"
        "M-F" -> "Mon–Fri"
        "WKENDS" -> "Weekends"
        else -> periodLabel(days, dayLabels::get) ?: return standalone()
    }
    val period = if (season.isEmpty()) weekdays else "$season · $weekdays"
    return AttendanceSchedule(period, attendanceHours(hours))
}

private val monthCodes = Month.entries.associate { it.name to it.name.take(3) } + ("SEPT" to "SEP")
private val dayLabels = buildMap {
    for (day in DayOfWeek.entries) {
        val code = day.name.take(3)
        val label = code.lowercase().replaceFirstChar(Char::uppercase)
        put(day.name, label)
        put(code, label)
    }
    put("TUES", "Tue")
    put("THUR", "Thu")
    put("THURS", "Thu")
    put("HOL", "Holidays")
    put("HOLS", "Holidays")
    put("HOLIDAY", "Holidays")
    put("FED HOLS", "Federal holidays")
}

// Keep a list of separate periods (APR & OCT) distinct from a continuous range (APR-OCT).
private fun periodLabel(text: String, label: (String) -> String?): String? =
    text.split('&', '+').map { part ->
        part.split("-", " TO ", limit = 2).map { label(it.trim()) ?: return null }.joinToString("–")
    }.joinToString(" & ")

private fun attendanceStatus(text: String): String? = when (text) {
    "UNATNDD", "UNATTENDED", "UNATTND", "UNATTNDD", "UNATND", "NOT ATTENDED" -> "Unattended"
    "IREG", "IRREG", "IRREG.", "IRREGULAR" -> "Irregular"
    "INTMT", "INTMNT", "INTERMITTENT" -> "Intermittent"
    "ON CALL", "ON-CALL" -> "On call"
    "DALGT", "DAYLIGHT" -> "Daylight hours"
    "CLSD", "CLOSED" -> "Closed"
    else -> null
}

private const val CLOCK = """(?:[01]\d|2[0-3])[0-5]\d"""
private val hoursRange = Regex(
    """^($CLOCK[LZ]?\+{0,2}|DAWN|SR)\s*(?:-| TO )\s*((?:$CLOCK|2400)[LZ]?\+{0,2}|DUSK|DARK|SS)(?=$|[\s,;.*])""",
)

private fun attendanceHours(hours: String): String {
    if (hours == "ALL") return "24 hours"
    attendanceStatus(hours)?.let { return it }
    // Format only the leading time range. Keep zone suffixes, overnight ranges and exceptions as published.
    val range = hoursRange.find(hours) ?: return hours
    val [from, to] = range.destructured
    return hours.replaceRange(range.range, "${from.clockLabel()}–${to.clockLabel()}")
}

private fun String.clockLabel() = when (this) {
    "SR" -> "Sunrise"
    "SS" -> "Sunset"
    "DAWN" -> "Dawn"
    "DUSK" -> "Dusk"
    "DARK" -> "Dark"
    else -> take(2) + ":" + drop(2)
}
