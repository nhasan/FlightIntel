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

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * What a NOTAM is about, from the keyword its text starts with, as the FAA
 * groups its NOTAM keywords. Lighting has no keyword of its own: it comes
 * under RWY, AD or OBST.
 */
enum class NotamSubject(val title: String, vararg val keywords: String) {
    RUNWAYS("Runways", "RWY"),
    TAXIWAYS("Taxiways and aprons", "TWY", "APRON"),
    AERODROME("Aerodrome", "AD"),
    PROCEDURES("Procedures and charts", "IAP", "ODP", "SID", "STAR", "VFP", "CHART", "DATA", "ROUTE"),
    NAVAIDS("Navaids", "NAV"),
    COMMUNICATIONS("Communications", "COM"),
    AIRSPACE("Airspace", "AIRSPACE", "SPECIAL", "SECURITY"),
    OBSTACLES("Obstacles", "OBST"),
    SERVICES("Services", "SVC"),
    OTHER("Other");

    companion object {
        fun of(keyword: String): NotamSubject = entries.firstOrNull { keyword in it.keywords } ?: OTHER
    }
}

/** Whether a NOTAM is in effect, or yet to start */
enum class NotamTiming { IN_EFFECT, UPCOMING }

/** What a NOTAM takes away, which pilots look for first */
enum class NotamRestriction(val label: String) { CLOSED("Closed"), OUT_OF_SERVICE("Out of service") }

/** A NOTAM as the screen shows it */
data class NotamItem(
    /** Tells NOTAMs apart, from one visit to the next */
    val key: String,
    /** As pilots know it, such as 12/031 or FDC 6/6816 */
    val number: String,
    /** The ICAO NOTAM it's also issued as, such as A5286/26 */
    val icaoNumber: String?,
    /** Where it is, when it isn't the location asked about */
    val otherLocation: String?,
    val subject: NotamSubject,
    val text: String,
    val start: Instant?,
    /** Null for a permanent NOTAM */
    val end: Instant?,
    val estimatedEnd: Boolean,
    val issued: Instant?,
    val updated: Instant?,
    val restriction: NotamRestriction?,
) {
    companion object {
        private val closed = Regex("(?<![A-Z0-9/])CLSD(?![A-Z0-9/])")
        private val outOfService = Regex("(?<![A-Z0-9/])(U/S|OTS|UNUSBL|UNUSABLE)(?![A-Z0-9/])")

        /** [notam], one of those at [location] */
        fun from(notam: Notam, location: String): NotamItem {
            val text = notam.text?.trim().orEmpty()
            val fdc = notam.classification == "FDC"
            return NotamItem(
                key = "${notam.classification}:${notam.notamID}",
                number = if (fdc) "FDC ${notam.notamID}" else notam.notamID.orEmpty(),
                icaoNumber = notam.xovernotamID?.trim()?.ifEmpty { null },
                otherLocation = notam.location?.takeIf { it != location },
                subject = NotamSubject.of(text.substringBefore(' ').trim()),
                text = text,
                start = notam.effectiveStart?.toInstant(),
                end = notam.effectiveEnd?.toInstant(),
                estimatedEnd = notam.estimatedEnd == "Y",
                issued = notam.issued?.toInstant(),
                updated = notam.lastUpdated?.toInstant(),
                restriction = when {
                    closed.containsMatchIn(text) -> NotamRestriction.CLOSED
                    outOfService.containsMatchIn(text) -> NotamRestriction.OUT_OF_SERVICE
                    else -> null
                },
            )
        }
    }
}

/** How the screen lays NOTAMs out, and words their times. */
object NotamDisplay {
    private val utcFormat = DateTimeFormatter.ofPattern("d MMM HH:mm'Z'", Locale.US).withZone(ZoneOffset.UTC)
    private val utcFormatWithYear = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm'Z'", Locale.US).withZone(ZoneOffset.UTC)

    fun timing(item: NotamItem, now: Instant): NotamTiming =
        if (item.start != null && item.start.isAfter(now)) NotamTiming.UPCOMING else NotamTiming.IN_EFFECT

    /**
     * [items] by subject, in the subjects' order, and in each, those in
     * effect first, what they close or put out of service first and then
     * the newest; then those to come, the soonest first.
     */
    fun arrange(items: List<NotamItem>, now: Instant): Map<NotamSubject, List<NotamItem>> {
        val order = compareBy<NotamItem> { timing(it, now) }
            .thenBy { if (timing(it, now) == NotamTiming.IN_EFFECT && it.restriction != null) 0 else 1 }
            .thenComparator { a, b ->
                if (timing(a, now) == NotamTiming.UPCOMING) compareValues(a.start, b.start)
                else compareValues(b.start, a.start)
            }
        return items.sortedWith(order).groupBy { it.subject }.toSortedMap()
    }

    /** Starts in 3 h, Ends in 40 min, Permanent or In effect */
    fun status(item: NotamItem, now: Instant): String = when {
        timing(item, now) == NotamTiming.UPCOMING -> "Starts in ${duration(Duration.between(now, item.start))}"
        item.end == null -> "Permanent"
        Duration.between(now, item.end) <= Duration.ofDays(1) -> "Ends in ${duration(Duration.between(now, item.end))}"
        else -> "In effect"
    }

    /** 40 min, 5 h or 3 d, rounded down, at least 1 min */
    fun duration(d: Duration): String = when {
        d < Duration.ofHours(1) -> "${maxOf(1, d.toMinutes())} min"
        d < Duration.ofHours(48) -> "${d.toHours()} h"
        else -> "${d.toDays()} d"
    }

    /** When it's in effect, in UTC: 12 Dec 04:08Z – 12 Dec 12:00Z */
    fun periodUtc(item: NotamItem, now: Instant): String = period(item) { utc(it, now) }

    /**
     * The same in [zone], each time with its zone, as daylight saving may
     * start or end between them: 11 Dec 23:08 EST – 12 Dec 07:00 EST. An
     * estimated end is marked on the UTC line only.
     */
    fun periodLocal(item: NotamItem, zone: ZoneId, now: Instant): String {
        val sameYear = DateTimeFormatter.ofPattern("d MMM HH:mm zzz", Locale.US).withZone(zone)
        val withYear = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm zzz", Locale.US).withZone(zone)
        val year = now.atZone(zone).year
        return period(item, markEstimate = false) { (if (it.atZone(zone).year == year) sameYear else withYear).format(it) }
    }

    private fun period(item: NotamItem, markEstimate: Boolean = true, format: (Instant) -> String): String {
        val start = item.start?.let(format) ?: "now"
        val end = when {
            item.end == null -> "permanent"
            item.estimatedEnd && markEstimate -> "${format(item.end)} est."
            else -> format(item.end)
        }
        return "$start – $end"
    }

    fun utc(time: Instant, now: Instant): String =
        (if (time.atZone(ZoneOffset.UTC).year == now.atZone(ZoneOffset.UTC).year) utcFormat else utcFormatWithYear)
            .format(time)

    /** The NOTAM as text to copy or share */
    fun asText(item: NotamItem, location: String, now: Instant): String = buildString {
        append(item.otherLocation ?: location).append(' ').append(item.number)
        item.icaoNumber?.let { append(" (").append(it).append(')') }
        append(" - ").append(item.text).append('\n')
        append(periodUtc(item, now))
    }

    /** NOTAMs not seen on the last visit; none on the first */
    fun newKeys(seenBefore: Set<String>?, current: Set<String>): Set<String> =
        if (seenBefore == null) emptySet() else current - seenBefore
}
