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

package com.nadmm.airports.notams

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * A field condition report (FICON), as a NOTAM gives it: RWY 27 FICON 5/5/5
 * 50 PCT 1/8IN DRY SN BA MEDIUM OBS AT 2612122343.
 */
data class NotamFieldCondition(
    /** What it reports on: RWY 27, TWY A, APRON ALL */
    val surface: String,
    /** A runway's condition codes, by thirds: 5/5/5 */
    val codes: String?,
    /** What's on it, readable: 50% 1/8 in dry snow */
    val conditions: String?,
    /** Braking action: medium, good to medium */
    val brakingAction: String?,
    val observed: Instant?,
    /** Until when the conditions aren't monitored, COND NOT MNT */
    val notMonitoredUntil: Instant?,
) {
    /** What it says, short: 5/5/5, 50% 1/8 in dry snow, braking action medium */
    val summary: String
        get() = listOfNotNull(codes, conditions, brakingAction?.let { "braking action $it" }).joinToString(", ")

    companion object {
        private val report = Regex("^(.*?)\\bFICON\\b(.*)$", RegexOption.DOT_MATCHES_ALL)
        private val observedAt = Regex("\\bOBS AT (\\d{10})\\.?")
        private val notMonitored = Regex("\\bCOND NOT MNT (\\d{10})-(\\d{10})\\.?")
        private val codesFirst = Regex("^(\\d/\\d/\\d)\\b")
        private val braking = Regex("\\bBA ((?:GOOD|MEDIUM|POOR|NIL)(?: TO (?:GOOD|MEDIUM|POOR|NIL))?)\\b")

        /** The words of a report, readable, as plain language has some of them */
        private val words = mapOf(
            "SN" to "snow", "PCT" to "%", "WID" to "wide", "FT" to "ft", "IN" to "in", "AND" to "and",
            "OVER" to "over", "PATCHY" to "patchy", "REMAINDER" to "remainder",
        )

        /** The report in [text], or null when it isn't a field condition report */
        fun parse(text: String): NotamFieldCondition? {
            val m = report.find(text.trim()) ?: return null
            val surface = m.groupValues[1].replace(Regex("\\s+"), " ").trim().ifEmpty { return null }
            var rest = m.groupValues[2].replace(Regex("\\s+"), " ").trim()

            val observed = observedAt.find(rest)?.let { dateTime(it.groupValues[1]) }
            rest = observedAt.replace(rest, " ")
            val unmonitored = notMonitored.find(rest)?.let { dateTime(it.groupValues[2]) }
            rest = notMonitored.replace(rest, " ")
            val codes = codesFirst.find(rest.trim())?.groupValues?.get(1)
            if (codes != null) rest = rest.trim().removePrefix(codes)
            val ba = braking.find(rest)?.groupValues?.get(1)?.lowercase()
            rest = braking.replace(rest, " ")

            return NotamFieldCondition(
                surface = surface,
                codes = codes,
                conditions = describe(rest),
                brakingAction = ba,
                observed = observed,
                notMonitoredUntil = unmonitored,
            )
        }

        /** 50 PCT 1/8IN DRY SN OVER COMPACTED SN as 50% 1/8 in dry snow over compacted snow */
        private fun describe(conditions: String): String? {
            val text = conditions.trim().trimEnd('.', ',').trim()
            if (text.isEmpty()) return null
            return text
                // 1/8IN and 24IN as 1/8 in and 24 in, 150FT as 150 ft
                .replace(Regex("(\\d)(IN|FT)\\b"), "$1 $2")
                .split(" ")
                .joinToString(" ") { words[it] ?: it.lowercase() }
                .replace(" %", "%")
        }

        /** YYMMDDhhmm, in UTC */
        private fun dateTime(value: String): Instant? = try {
            LocalDateTime.of(
                2000 + value.take(2).toInt(), value.substring(2, 4).toInt(), value.substring(4, 6).toInt(),
                value.substring(6, 8).toInt(), value.substring(8, 10).toInt(),
            ).toInstant(ZoneOffset.UTC)
        } catch (_: DateTimeException) {
            null
        }
    }
}
