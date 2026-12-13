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

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneOffset
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** A time a scheduled NOTAM is active, from [start] to [end] */
data class NotamWindow(val start: Instant, val end: Instant) {
    fun contains(time: Instant) = !time.isBefore(start) && time.isBefore(end)
}

/**
 * When, within its period, a NOTAM is active, from its schedule (item D),
 * in UTC: DLY 1100-2300, 0900-1800, MON-FRI 1300-2100, 13-17 1100-2300,
 * DEC 29-JAN 02 0500-2359, SR-SS, H24, several of these after one another.
 * [parse] gives null for a schedule it doesn't fully understand, such as one
 * with exceptions (EXC), so the app never claims more than the text says.
 */
class NotamSchedule private constructor(
    private val segments: List<Segment>,
    /** Given outright, 2612131900 TO 2612141100 */
    private val windows: List<NotamWindow>,
    private val start: Instant?,
    private val end: Instant?,
    private val position: NotamPosition?,
) {
    /** The days a segment applies to, and its times on those days */
    private class Segment(val days: (LocalDate) -> Boolean, val times: List<Times>)

    /** A time of day, or sunrise or sunset at the NOTAM's position */
    private sealed interface At {
        data class Clock(val time: LocalTime) : At
        data object Sunrise : At
        data object Sunset : At
    }

    /** From [from] to [to] on a day; past midnight when [to] isn't after [from], and all day for H24 */
    private data class Times(val from: At, val to: At)

    /**
     * The window [now] is in, or the next one, within the NOTAM's period;
     * null when there's none in the next year.
     */
    fun windowAt(now: Instant): NotamWindow? {
        if (windows.isNotEmpty()) {
            return windows.map { clip(it) }.filter { it.end.isAfter(now) && it.start.isBefore(it.end) }
                .minByOrNull { it.start }
        }
        val today = now.atOffset(ZoneOffset.UTC).toLocalDate()
        // From yesterday, for a window that runs past midnight into today
        for (offset in -1L..DAYS_AHEAD) {
            val day = today.plusDays(offset)
            for (segment in segments) {
                if (!segment.days(day)) continue
                for (times in segment.times) {
                    val window = clip(window(day, times) ?: continue)
                    if (window.end.isAfter(now) && window.start.isBefore(window.end)) return window
                }
            }
            // Past the NOTAM's end, there's nothing more
            if (end != null && day.atStartOfDay().toInstant(ZoneOffset.UTC).isAfter(end)) return null
        }
        return null
    }

    /** [window] within the NOTAM's period */
    private fun clip(window: NotamWindow): NotamWindow {
        var w = window
        start?.let { if (w.start.isBefore(it)) w = w.copy(start = it) }
        end?.let { if (w.end.isAfter(it)) w = w.copy(end = it) }
        return w
    }

    private fun window(day: LocalDate, times: Times): NotamWindow? {
        val from = instant(day, times.from) ?: return null
        var to = instant(day, times.to) ?: return null
        if (!to.isAfter(from)) to = to.plus(Duration.ofDays(1))
        return NotamWindow(from, to)
    }

    private fun instant(day: LocalDate, at: At): Instant? = when (at) {
        is At.Clock -> day.atTime(at.time).toInstant(ZoneOffset.UTC)
        At.Sunrise -> position?.let { Sun.rise(day, it) }
        At.Sunset -> position?.let { Sun.set(day, it) }
    }

    companion object {
        /** How far ahead the next window is looked for */
        private const val DAYS_AHEAD = 370L

        private val MONTHS = Month.entries.associateBy { it.name.take(3) }
        private val WEEKDAYS = DayOfWeek.entries.associateBy { it.name.take(3) }

        private val timeRange = Regex("^(\\d{4}|SR|SS)[-/](\\d{4}|SR|SS)$")
        private val dayNumber = Regex("^(\\d{1,2})$")
        private val dayRange = Regex("^(\\d{1,2})-(\\d{1,2})$")
        private val weekdayRange = Regex("^([A-Z]{3})-([A-Z]{3})$")
        private val monthDayRange = Regex("^([A-Z]{3})(\\d{1,2})-([A-Z]{3})(\\d{1,2})$")
        /** 2612131900 TO 2612141100: from and to, YYMMDDhhmm */
        private val dateTimeRange = Regex("\\b(\\d{10}) TO (\\d{10})\\b")
        private val allDay = Times(At.Clock(LocalTime.MIDNIGHT), At.Clock(LocalTime.MIDNIGHT))

        /**
         * The schedule [text] says, for a NOTAM in effect from [start] to [end]:
         * dates without a month are in the month of [start], or the months
         * after it as their numbers wrap. Sunrise and sunset need [position].
         * Null when any part isn't understood.
         */
        fun parse(text: String?, start: Instant?, end: Instant?, position: NotamPosition?): NotamSchedule? {
            if (text.isNullOrBlank()) return null
            // Windows given outright, and nothing else
            val given = ArrayList<NotamWindow>()
            for (m in dateTimeRange.findAll(text.uppercase())) {
                given += NotamWindow(dateTime(m.groupValues[1]) ?: return null, dateTime(m.groupValues[2]) ?: return null)
            }
            if (given.isNotEmpty()) {
                if (dateTimeRange.replace(text.uppercase(), " ").isNotBlank()) return null
                return NotamSchedule(emptyList(), given, start, end, position)
            }
            val tokens = tokens(text) ?: return null
            val first = (start ?: return null).atOffset(ZoneOffset.UTC).toLocalDate()
            val segments = ArrayList<Segment>()
            var days: MutableList<(LocalDate) -> Boolean> = ArrayList()
            var times = ArrayList<Times>()
            // Where bare dates are counted from, as they run on
            var month = first.withDayOfMonth(1)
            var lastDay = 0
            fun date(day: Int): LocalDate? {
                if (day < lastDay) month = month.plusMonths(1)
                lastDay = day
                return if (day in 1..month.lengthOfMonth()) month.withDayOfMonth(day) else null
            }
            fun endSegment(last: Boolean = false) {
                // Days with no times, MON TUE WED: all day on those days
                if (times.isEmpty() && last && days.isNotEmpty()) times += allDay
                if (times.isEmpty()) return
                val checks = days.toList()
                segments += Segment({ d -> checks.isEmpty() || checks.any { it(d) } }, times.toList())
                days = ArrayList()
                times = ArrayList()
            }
            for (token in tokens) {
                val time = times(token)
                if (time != null) {
                    if (time.from.isSun() || time.to.isSun()) if (position == null) return null
                    times += time
                    continue
                }
                // Days after times start the next part
                if (times.isNotEmpty()) endSegment()
                when {
                    token == "DLY" || token == "EVERY" || token == "EV" -> {}
                    token == "," -> {}
                    token in WEEKDAYS -> WEEKDAYS.getValue(token).let { w -> days += { it.dayOfWeek == w } }
                    weekdayRange.matches(token) -> {
                        val (a, b) = weekdayRange.find(token)!!.destructured
                        val from = WEEKDAYS[a] ?: return null
                        val to = WEEKDAYS[b] ?: return null
                        days += { d -> inWeekdayRange(d.dayOfWeek, from, to) }
                    }
                    token in MONTHS -> {
                        val m = MONTHS.getValue(token)
                        var next = first.withDayOfMonth(1).withMonth(m.value)
                        if (next.isBefore(first.withDayOfMonth(1))) next = next.plusYears(1)
                        month = next
                        lastDay = 0
                    }
                    monthDayRange.matches(token) -> {
                        val (m1, d1, m2, d2) = monthDayRange.find(token)!!.destructured
                        val a = monthDay(first, MONTHS[m1] ?: return null, d1.toInt()) ?: return null
                        var b = monthDay(first, MONTHS[m2] ?: return null, d2.toInt()) ?: return null
                        if (b.isBefore(a)) b = b.plusYears(1)
                        days += { d -> !d.isBefore(a) && !d.isAfter(b) }
                    }
                    dayRange.matches(token) -> {
                        val (d1, d2) = dayRange.find(token)!!.destructured
                        val a = date(d1.toInt()) ?: return null
                        val b = date(d2.toInt()) ?: return null
                        days += { d -> !d.isBefore(a) && !d.isAfter(b) }
                    }
                    dayNumber.matches(token) -> {
                        val a = date(token.toInt()) ?: return null
                        days += { d -> d == a }
                    }
                    else -> return null
                }
            }
            endSegment(last = true)
            if (segments.isEmpty()) return null
            return NotamSchedule(segments, emptyList(), start, end, position)
        }

        /** [text] as tokens: a range such as 1100-2300 or SEP30-OCT05 is one; null for EXC and the like */
        private fun tokens(text: String): List<String>? {
            var t = text.uppercase()
            if (Regex("\\bEXC\\b|\\bPLUS\\b|\\bMINUS\\b").containsMatchIn(t)) return null
            t = t.replace("DAILY", "DLY").replace(Regex("\\bBTN\\b|\\bAND\\b"), " ")
            // 1100 - 2300 and SEP 30 - OCT 05 as one token each
            t = t.replace(Regex("\\s*([-/])\\s*"), "$1")
            t = t.replace(Regex("\\b([A-Z]{3}) (\\d{1,2})-([A-Z]{3}) (\\d{1,2})\\b"), "$1$2-$3$4")
            t = t.replace(",", " , ")
            return t.split(Regex("\\s+")).filter { it.isNotEmpty() }
        }

        private fun times(token: String): Times? {
            when (token) {
                "H24" -> return allDay
                "HJ" -> return Times(At.Sunrise, At.Sunset)
                "HN" -> return Times(At.Sunset, At.Sunrise)
            }
            val m = timeRange.find(token) ?: return null
            return Times(at(m.groupValues[1]) ?: return null, at(m.groupValues[2]) ?: return null)
        }

        private fun at(value: String): At? = when (value) {
            "SR" -> At.Sunrise
            "SS" -> At.Sunset
            // 2400 as the end of the day
            "2400" -> At.Clock(LocalTime.MIDNIGHT)
            else -> {
                val h = value.take(2).toInt()
                val m = value.drop(2).toInt()
                if (h > 23 || m > 59) null else At.Clock(LocalTime.of(h, m))
            }
        }

        /** YYMMDDhhmm, in UTC */
        private fun dateTime(value: String): Instant? = try {
            LocalDate.of(2000 + value.take(2).toInt(), value.substring(2, 4).toInt(), value.substring(4, 6).toInt())
                .atTime(value.substring(6, 8).toInt(), value.substring(8, 10).toInt()).toInstant(ZoneOffset.UTC)
        } catch (_: java.time.DateTimeException) {
            null
        }

        private fun At.isSun() = this == At.Sunrise || this == At.Sunset

        private fun inWeekdayRange(day: DayOfWeek, from: DayOfWeek, to: DayOfWeek): Boolean {
            val d = day.value
            return if (from.value <= to.value) d in from.value..to.value else d >= from.value || d <= to.value
        }

        private fun monthDay(first: LocalDate, month: Month, day: Int): LocalDate? {
            var date = first.withDayOfMonth(1).withMonth(month.value)
            if (date.isBefore(first.withDayOfMonth(1))) date = date.plusYears(1)
            return if (day in 1..date.lengthOfMonth()) date.withDayOfMonth(day) else null
        }
    }
}

/** Sunrise and sunset, NOAA's way, accurate to a minute or two */
private object Sun {
    fun rise(day: LocalDate, at: NotamPosition) = time(day, at, rising = true)
    fun set(day: LocalDate, at: NotamPosition) = time(day, at, rising = false)

    /** Null where the sun doesn't rise or set that day */
    private fun time(day: LocalDate, at: NotamPosition, rising: Boolean): Instant? {
        val n = day.dayOfYear
        val gamma = 2 * Math.PI / 365 * (n - 1)
        val eqTime = 229.18 * (0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma) -
            0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma))
        val decl = 0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma) - 0.006758 * cos(2 * gamma) +
            0.000907 * sin(2 * gamma) - 0.002697 * cos(3 * gamma) + 0.00148 * sin(3 * gamma)
        val lat = Math.toRadians(at.latitude)
        val cosHa = cos(Math.toRadians(90.833)) / (cos(lat) * cos(decl)) - tan(lat) * tan(decl)
        if (cosHa < -1 || cosHa > 1) return null
        val ha = Math.toDegrees(acos(cosHa))
        val minutes = 720 - 4 * (at.longitude + if (rising) ha else -ha) - eqTime
        return day.atStartOfDay().toInstant(ZoneOffset.UTC).plusSeconds((minutes * 60).toLong())
    }
}
