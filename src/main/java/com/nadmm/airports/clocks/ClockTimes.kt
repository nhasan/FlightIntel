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

package com.nadmm.airports.clocks

import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clock = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)
private val date = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.US)
private val abbreviation = DateTimeFormatter.ofPattern("zzz", Locale.US)

internal data class HomeZone(val code: String, val zone: ZoneId)

internal fun homeZone(code: String, zoneId: String?): HomeZone? {
    if (code.isBlank() || zoneId.isNullOrBlank()) return null
    return try {
        HomeZone(code, ZoneId.of(zoneId))
    } catch (_: DateTimeException) {
        null
    }
}

internal data class ClockPreferences(val localFirst: Boolean = true, val home: HomeZone? = null)
internal data class ClockReading(val label: String, val zone: String, val time: String, val date: String)

private fun zoneName(now: Instant, zone: ZoneId): String =
    if (zone.normalized() == ZoneOffset.UTC) "UTC" else abbreviation.format(now.atZone(zone))

/** Use the same instant for all dates, even when crossing midnight. */
internal fun ClockPreferences.readings(now: Instant, local: ZoneId): List<ClockReading> {
    fun reading(label: String, zone: ZoneId): ClockReading {
        val atZone = now.atZone(zone)
        return ClockReading(label, zoneName(now, zone), clock.format(atZone), date.format(atZone))
    }

    // A matching offset today is insufficient. The zones can differ after a daylight saving change.
    val shared = home != null && home.zone.rules == local.rules
    val device = reading(if (shared) "Local · Home ${home.code}" else "Local", local)
    val utc = reading("UTC", ZoneOffset.UTC)
    return buildList {
        if (localFirst) {
            add(device)
            add(utc)
        } else {
            add(utc)
            add(device)
        }
        if (home != null && !shared) add(reading("Home · ${home.code}", home.zone))
    }
}

internal fun endTime(end: Instant, localFirst: Boolean, local: ZoneId): String {
    val zone = if (localFirst) local else ZoneOffset.UTC
    return "${clock.format(end.atZone(zone))} ${zoneName(end, zone)}"
}
