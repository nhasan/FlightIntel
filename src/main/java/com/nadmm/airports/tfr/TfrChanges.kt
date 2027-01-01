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

@file:MustUseReturnValues

package com.nadmm.airports.tfr

import com.nadmm.airports.notams.NotamVisit
import com.nadmm.airports.tfr.TfrList.Altitude
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrWindow
import com.nadmm.airports.tfr.TfrList.TimedArea
import java.security.MessageDigest

private val whitespace = Regex("""\s+""")

internal fun tfrHistoryKey(airport: String?) =
    airport?.let { "airport:${it.trim().uppercase()}" } ?: "nationwide"

/** Compare the whole published notice, independent of the feed timestamps, clock and map position. */
internal fun Tfr.fingerprint(): String {
    val content = buildString {
        fun fields(vararg values: Any?) {
            for (value in values) {
                if (value is String) append(value.trim().replace(whitespace, " "))
                else if (value != null) append(value)
                append('\u0000')
            }
        }

        fun times(area: TimedArea) {
            fields(area.activeTime, area.expireTime, area.dailyStart, area.dailyEnd, area.invalidTimes)
        }

        fun windows(entries: List<TfrWindow>) {
            fields(entries.size)
            for (window in entries) {
                times(window)
                fields(window.dayCodes.map { it.trim().uppercase() }.distinct().sorted().joinToString(","))
            }
        }

        fun limits(area: TimedArea, min: Altitude?, max: Altitude?) {
            fields(min?.feet, min?.type, max?.feet, max?.type)
            times(area)
            windows(area.windows)
        }

        fields(name, type, city, state, facility, facilityType, facilityName, reason, authority,
            restriction, replacedNotamId, replacedReason, text.noticeText(), activeTime, expireTime,
            invalidTimes, minAltitudeFeet, minAltitudeType, maxAltitudeFeet, maxAltitudeType)
        fields(instructions.size)
        for (instruction in instructions) fields(instruction)
        windows(unmappedWindows)
        fields(areas.size)
        for (area in areas) {
            fields(area.name, area.parts.size)
            limits(area, area.minAltitude, area.maxAltitude)
            for (part in area.parts) {
                fields(part.excluded, part.vertices.size)
                for (vertex in part.vertices) {
                    val fix = vertex.fix
                    fields(vertex.type, vertex.latitude, vertex.longitude, vertex.radius,
                        fix?.navaid, fix?.navaidType, fix?.ident, fix?.bearing, fix?.distance)
                }
            }
        }
        fields(shapes.size)
        for (shape in shapes) {
            limits(shape, shape.minAltitude, shape.maxAltitude)
            append(shape.latitudes.contentToString())
            append(shape.longitudes.contentToString())
        }
    }
    return MessageDigest.getInstance("SHA-256").digest(content.toByteArray()).toHexString()
}

/** A switch can open directly in a future preview. Wait until the live overview is shown
 * to record its first visit. Re-evaluate expired areas at that instant without another fetch. */
internal class TfrLiveVisit(
    private val feed: TfrFeed, private val visit: NotamVisit, private val airport: TfrSearch?,
) {
    fun record(live: Long): ArrayList<String>? {
        if (!feed.refreshFailed) visit.record(feed.versions(airport, live))
        return visit.baselineEntries()
    }
}

private fun TfrFeed.versions(airport: TfrSearch?, live: Long): Map<String, String> {
    val notices = if (airport != null) airport.nearby(list.entries, live).map { it.tfr }
    else list.entries.filter { it.statusAt(live) != TfrStatus.EXPIRED }
    return notices.associate { requireNotNull(it.notamId) to it.publishedVersion }
}

/** Airport Info only counts notices. Only opening or refreshing the list records a visit. */
internal fun TfrFeed.resultsFor(
    visit: NotamVisit,
    airport: TfrSearch?,
    device: TfrSearch?,
    live: Long = System.currentTimeMillis(),
    recordVisit: Boolean = true,
): TfrResults {
    // Use the live scope before search, filters or preview. Never mark other airports' TFRs as seen.
    val changes = visit.compare(versions(airport, live), successful = recordVisit && !refreshFailed)
    return TfrResults(list.entries, airport, device, changes)
}
