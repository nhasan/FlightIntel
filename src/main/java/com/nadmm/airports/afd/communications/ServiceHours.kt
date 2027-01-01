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

package com.nadmm.airports.afd.communications

import java.time.Month

internal data class SeasonHours(val period: String, val hours: String)

internal data class ServiceHours(val service: String, val published: String) {
    val seasons = seasonalHours(published)
    val display = if (published == "24") "24 hours" else published
}

private const val CLOCK = """(?:[01]\d|2[0-3])[0-5]\d"""
private val timeRange = Regex("""(?<!\d)($CLOCK)\s*-\s*($CLOCK|2400)(?!\d)""")
private val monthNames = Month.entries.associateBy { it.name.take(3) }
private val calendarDate = Regex("""(\d{1,2})?\s*([A-Z]{3})\s*(\d{1,2})?""")
private val withinMonth = Regex("""([A-Z]{3})\s*(\d{1,2})\s*-\s*(\d{1,2})""")
private val weekdayDate = Regex("""(1ST|2ND|3RD|4TH|5TH) (SUN|MON|TUE|WED|THU|FRI|SAT) IN ([A-Z]{3})""")

/**
 * FADDS uses both "0700-2200 1 APR - 31 OCT" and "APR 1-OCT 31 0700-2200".
 * Split only complete schedules so exceptions and time zones stay with their hours.
 */
private fun seasonalHours(published: String): List<SeasonHours> {
    val text = published.trim().removeSuffix(".")
    val times = timeRange.findAll(text).toList()
    if (times.size < 2) return emptyList()
    val timeFirst = times.first().range.first == 0
    if (!timeFirst && times.last().range.last != text.lastIndex) return emptyList()
    return times.mapIndexed { index, time ->
        val period = if (timeFirst) {
            val next = times.getOrNull(index + 1)?.range?.first ?: text.length
            text.substring(time.range.last + 1, next)
        } else {
            val previous = times.getOrNull(index - 1)?.range?.last ?: -1
            text.substring(previous + 1, time.range.first)
        }
        val trimmed = period.trim(' ', ',', ';', '.').removeSuffix("-").trimEnd()
        val label = seasonLabel(trimmed.removeSurrounding("(", ")")) ?: return emptyList()
        val [start, end] = time.destructured
        SeasonHours(label, "${start.clock()}–${end.clock()}")
    }
}

private fun String.clock() = take(2) + ":" + takeLast(2)
private fun String.shortName() = lowercase().replaceFirstChar(Char::uppercase)

private fun seasonLabel(dates: String): String? {
    when (dates) {
        "DALGT TIME", "DAYLIGHT TIME" -> return "Daylight time"
        "STANDARD TIME" -> return "Standard time"
        "EST", "EDT", "CST", "CDT", "MST", "MDT", "PST", "PDT", "AKST", "AKDT" -> return dates
    }
    withinMonth.matchEntire(dates)?.let {
        val [code, first, last] = it.destructured
        val month = monthNames[code] ?: return null
        if (first.toInt() !in 1..last.toInt() || last.toInt() > month.maxLength()) return null
        return "${first.toInt()}–${last.toInt()} ${code.shortName()}"
    }
    val parts = dates.split('-')
    if (parts.size != 2) return null
    return parts.map { seasonDate(it.trim()) ?: return null }.joinToString(" – ")
}

internal fun seasonDate(text: String): String? {
    weekdayDate.matchEntire(text)?.let {
        val [ordinal, weekday, month] = it.destructured
        if (month !in monthNames) return null
        return "${ordinal.lowercase()} ${weekday.shortName()} in ${month.shortName()}"
    }
    val [before, code, after] = calendarDate.matchEntire(text)?.destructured ?: return null
    if (before.isNotEmpty() && after.isNotEmpty()) return null
    val month = monthNames[code] ?: return null
    val day = (before + after).toIntOrNull() ?: return code.shortName()
    if (day !in 1..month.maxLength()) return null
    return "$day ${code.shortName()}"
}
