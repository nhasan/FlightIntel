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
    /** Item D: when, within its period, it's in effect, such as SAT 1730-2359 */
    val schedule: String? = null,
    /** From the Q-line: I, V or IV, for IFR, VFR or both */
    val traffic: String? = null,
    /** From the Q-line: the lower and upper flight levels, 0 and 999 for all */
    val lowerFl: Int? = null,
    val upperFl: Int? = null,
    /** From the Q-line: the radius in NM of the area it covers */
    val radiusNm: Int? = null,
    /** The whole NOTAM in ICAO format, when it's given */
    val icaoText: String? = null,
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
                schedule = NotamDisplay.schedule(notam.schedule),
                traffic = notam.traffic?.trim()?.ifEmpty { null },
                lowerFl = notam.minimumFL,
                upperFl = notam.maximumFL,
                radiusNm = notam.radius,
                icaoText = notam.icaoText?.trim()?.ifEmpty { null },
            )
        }
    }
}

/** How the screen lays NOTAMs out, and words their times. */
object NotamDisplay {
    private val utcFormat = DateTimeFormatter.ofPattern("d MMM HH:mm'Z'", Locale.US).withZone(ZoneOffset.UTC)
    private val utcFormatWithYear = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm'Z'", Locale.US).withZone(ZoneOffset.UTC)

    /**
     * [items] not yet ended. A copy kept on the device, or a screen left
     * open, may hold some that have.
     */
    fun current(items: List<NotamItem>, now: Instant): List<NotamItem> =
        items.filter { it.end == null || it.end.isAfter(now) }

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

    /**
     * When it's in effect: in UTC, 12 Dec 04:08Z – 12 Dec 12:00Z, or in
     * [zone], each time with its zone, as daylight saving may start or end
     * between them: 11 Dec 23:08 EST – 12 Dec 07:00 EST.
     */
    fun period(item: NotamItem, zone: ZoneId?, now: Instant): String {
        val start = item.start?.let { time(it, zone, now) } ?: "now"
        val end = when {
            item.end == null -> "permanent"
            item.estimatedEnd -> "${time(item.end, zone, now)} est."
            else -> time(item.end, zone, now)
        }
        return "$start – $end"
    }

    /** [time] in UTC, 12 Dec 04:08Z, or in [zone], 11 Dec 23:08 EST; with the year when it isn't this one */
    fun time(time: Instant, zone: ZoneId?, now: Instant): String {
        val z = zone ?: ZoneOffset.UTC
        val withYear = time.atZone(z).year != now.atZone(z).year
        val format = when {
            zone == null -> if (withYear) utcFormatWithYear else utcFormat
            withYear -> DateTimeFormatter.ofPattern("d MMM yyyy HH:mm zzz", Locale.US).withZone(zone)
            else -> DateTimeFormatter.ofPattern("d MMM HH:mm zzz", Locale.US).withZone(zone)
        }
        return format.format(time)
    }

    /** The NOTAM as text to copy or share, its times in UTC or [zone] */
    fun asText(item: NotamItem, location: String, zone: ZoneId?, now: Instant): String = buildString {
        append(item.otherLocation ?: location).append(' ').append(item.number)
        item.icaoNumber?.let { append(" (").append(it).append(')') }
        append(" - ").append(item.text).append('\n')
        append(period(item, zone, now))
    }

    /** How fresh the NOTAMs are: just now, 3 min ago, 2 h ago; short, to fit the title bar */
    fun age(fetchedAt: Instant, now: Instant): String {
        val age = Duration.between(fetchedAt, now)
        return if (age < Duration.ofMinutes(1)) "just now" else "${duration(age)} ago"
    }

    /**
     * The title bar's second line: what [name]s the location, how many
     * NOTAMs there are and how fresh they are, as many of those as are known.
     */
    fun subtitle(name: String?, count: Int?, fetchedAt: Instant?, now: Instant): String =
        (listOfNotNull(name?.takeIf { it.isNotBlank() }) + subtitleDetails(count, fetchedAt, now))
            .joinToString(SEPARATOR)

    /** The parts of [subtitle] after the name, which always show */
    fun subtitleDetails(count: Int?, fetchedAt: Instant?, now: Instant): List<String> =
        listOfNotNull(count?.toString(), fetchedAt?.let { age(it, now) })

    const val SEPARATOR = " · "

    /**
     * Item D as pilots read it: NMS gives some as a description and the ICAO
     * form, Daily:1100-0001~DLY 1100-0001, of which this keeps DLY 1100-0001.
     */
    fun schedule(raw: String?): String? = raw?.substringAfter('~')?.trim()?.ifEmpty { null }

    /**
     * What the Q-line tells beyond the usual, or null when nothing does:
     * the levels when they aren't the surface to unlimited, SFC – FL030;
     * IFR only or VFR only; and a radius other than the usual 5 NM.
     */
    fun qLineDetails(item: NotamItem): String? {
        val parts = buildList {
            val lower = item.lowerFl
            val upper = item.upperFl
            if (lower != null && upper != null && (lower != 0 || upper != 999)) {
                add("${flightLevel(lower)} – ${flightLevel(upper)}")
            }
            when (item.traffic) {
                "I" -> add("IFR only")
                "V" -> add("VFR only")
            }
            item.radiusNm?.takeIf { it != 5 && it > 0 }?.let { add("$it NM radius") }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(SEPARATOR)
    }

    /** SFC for 0, UNL for 999, else FL030 */
    private fun flightLevel(level: Int) = when (level) {
        0 -> "SFC"
        999 -> "UNL"
        else -> String.format(Locale.US, "FL%03d", level)
    }

    /** NOTAMs not seen on the last visit; none on the first */
    fun newKeys(seenBefore: Set<String>?, current: Set<String>): Set<String> =
        if (seenBefore == null) emptySet() else current - seenBefore
}
