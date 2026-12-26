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
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

internal enum class SolarEvent(val label: String) {
    DAWN("Civil dawn"), RISE("Sunrise"), SET("Sunset"), DUSK("Civil dusk");

    val horizon get() = this == RISE || this == SET
}

internal data class SolarCrossing(val event: SolarEvent, val time: Instant)

internal data class NightPeriod(val active: Boolean, val nextChange: Instant?)

/** Times are calculated for the airport's calendar day, independently of the display preference. */
internal class AirportSunTimes(
    val date: LocalDate,
    val zone: ZoneId?,
    crossings: List<SolarCrossing>,
    val aboveHorizonAtStart: Boolean,
    private val darkAtStart: Boolean,
) {
    val today = crossings.filter { it.time.atZone(zone ?: ZoneOffset.UTC).toLocalDate() == date }
    val horizon = today.filter { it.event.horizon }
    private val twilight = crossings.filterNot { it.event.horizon }

    // 14 CFR 1.1. A high-latitude day can have civil twilight without a sunrise, or neither.
    fun logging(now: Instant): NightPeriod {
        val last = twilight.lastOrNull { it.time <= now }
        val night = if (last == null) darkAtStart else last.event == SolarEvent.DUSK
        return NightPeriod(night, twilight.firstOrNull { it.time > now }?.time)
    }

    // 14 CFR 61.57(b). Pair consecutive events in real time, including across midnight and DST.
    // The interval disappears entirely if the night is two hours or shorter.
    private val sun = crossings.filter { it.event.horizon }
    private val windows = sun.zipWithNext().mapNotNull { [set, rise] ->
        if (set.event != SolarEvent.SET || rise.event != SolarEvent.RISE) return@mapNotNull null
        val start = set.time.plusSeconds(HOUR)
        val end = rise.time.minusSeconds(HOUR)
        if (start < end) start..<end else null
    }

    fun passengerWindow(now: Instant): NightPeriod? {
        // At either edge of polar night a lone rise or set cannot establish a complete interval.
        val previous = sun.lastOrNull { it.time <= now }
        val following = sun.firstOrNull { it.time > now }
        val below = if (previous == null) !aboveHorizonAtStart else previous.event == SolarEvent.SET
        if (below && (previous == null || following == null)) return null
        for (window in windows) {
            if (now in window) return NightPeriod(true, window.endExclusive)
            if (now < window.start) return NightPeriod(false, window.start)
        }
        return NightPeriod(false, null)
    }
}

internal fun airportSunTimes(
    latitude: Double?, longitude: Double?, zone: ZoneId?, date: LocalDate,
): AirportSunTimes? {
    if (latitude == null || latitude !in -90.0..90.0 || longitude == null || longitude !in -180.0..180.0) return null
    val clock = zone ?: ZoneOffset.UTC
    val start = date.atStartOfDay(clock).toEpochSecond()
    val sun = SunPosition(latitude, longitude)
    val initial = sun.elevation(start)
    // Include last night's sunset and enough of the next two dates to close tomorrow night's window.
    val events = sun.crossings(
        date.minusDays(1).atStartOfDay(clock).toEpochSecond(),
        date.plusDays(3).atStartOfDay(clock).toEpochSecond(),
    )
    return AirportSunTimes(date, zone, events, initial >= HORIZON, initial < CIVIL)
}

// Sine of the Sun's geometric altitude at each crossing. The horizon includes the standard
// refraction and solar radius. See https://aa.usno.navy.mil/faq/RST_defs
private val HORIZON = sin(Math.toRadians(-50.0 / 60.0))
private val CIVIL = sin(Math.toRadians(-6.0))
private const val J2000 = 946728000L // 2000-01-01 12:00 UTC
private const val HOUR = 3600L

private class SunPosition(latitude: Double, longitude: Double) {
    private val sinLatitude = sin(Math.toRadians(latitude))
    private val cosLatitude = cos(Math.toRadians(latitude))
    private val longitudeRadians = Math.toRadians(longitude)

    /** US Naval Observatory approximate solar coordinates, https://aa.usno.navy.mil/faq/sun_approx */
    fun elevation(second: Long): Double {
        val days = (second - J2000) / 86400.0
        val anomaly = Math.toRadians(357.529 + 0.98560028 * days)
        val mean = Math.toRadians(280.459 + 0.98564736 * days)
        val ecliptic = mean + Math.toRadians(1.915 * sin(anomaly) + 0.020 * sin(2 * anomaly))
        val tilt = Math.toRadians(23.439 - 0.00000036 * days)
        val sinDeclination = sin(tilt) * sin(ecliptic)
        val rightAscension = atan2(cos(tilt) * sin(ecliptic), cos(ecliptic))
        val hourAngle = 2 * PI * (days % 1) + longitudeRadians + mean - rightAscension
        return sinLatitude * sinDeclination + cosLatitude * sqrt(1 - sinDeclination * sinDeclination) * cos(hourAngle)
    }

    /** Split at the actual daily maxima and minima so even a short dip below a threshold is visible. */
    fun crossings(start: Long, end: Long): List<SolarCrossing> = buildList {
        var left = start
        fun interval(right: Long) {
            val from = elevation(left)
            val to = elevation(right)
            fun cross(level: Double, event: SolarEvent) {
                if ((from < level) == (to < level)) return
                var a = left
                var b = right
                while (b - a > 1) {
                    val mid = a + (b - a) / 2
                    if ((elevation(mid) < level) == (from < level)) a = mid else b = mid
                }
                // The almanac and live clock both use minute resolution. Change state at the displayed minute.
                add(SolarCrossing(event, Instant.ofEpochSecond(Math.floorDiv(b + 30, 60) * 60)))
            }
            if (to > from) {
                cross(CIVIL, SolarEvent.DAWN)
                cross(HORIZON, SolarEvent.RISE)
            } else {
                cross(HORIZON, SolarEvent.SET)
                cross(CIVIL, SolarEvent.DUSK)
            }
            left = right
        }

        var previous = elevation(start - HOUR)
        var current = elevation(start)
        var time = start
        while (time <= end + HOUR) {
            val next = elevation(time + HOUR)
            if ((current > previous) != (next > current)) {
                val peak = extremum(time, maximum = current > previous)
                if (peak in (left + 1)..<end) interval(peak)
            }
            previous = current
            current = next
            time += HOUR
        }
        interval(end)
    }

    private fun extremum(time: Long, maximum: Boolean): Long {
        var a = time - HOUR
        var b = time + HOUR
        while (b - a > 2) {
            val third = (b - a) / 3
            if ((elevation(a + third) < elevation(b - third)) == maximum) a += third else b -= third
        }
        return a + (b - a) / 2
    }
}
