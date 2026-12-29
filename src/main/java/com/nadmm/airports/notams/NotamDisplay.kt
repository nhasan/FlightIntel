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

import com.nadmm.airports.utils.expirationLabel
import com.nadmm.airports.utils.remainingTime
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * What a NOTAM is about, as the FAA groups its NOTAM keywords: from its
 * Q-code when it has one that says, else from the word its text starts
 * with. That's the FAA keyword, or for some NOTAMs from abroad, the first
 * word of their text. Lighting has no group of its own: it comes under
 * runways, taxiways, the aerodrome or obstacles.
 */
enum class NotamSubject(val title: String, vararg val keywords: String) {
    RUNWAYS("Runways", "RWY"),
    TAXIWAYS("Taxiways and aprons", "TWY", "APRON"),
    AERODROME("Aerodrome", "AD", "AERODROME"),
    // DVA, a diverse vector area, as FAA Order JO 7930.2 §7-1 lists it
    PROCEDURES("Procedures and charts", "IAP", "ODP", "SID", "STAR", "VFP", "CHART", "DATA", "ROUTE", "DVA", "TRIGGER"),
    NAVAIDS("Navaids", "NAV", "ILS"),
    COMMUNICATIONS("Communications", "COM"),
    AIRSPACE(
        "Airspace", "AIRSPACE", "SPECIAL", "SECURITY", "UNMANNED", "UA", "UAS", "RPAS", "RESTRICTED", "DANGER",
    ),
    OBSTACLES("Obstacles", "OBST", "CRANE"),
    SERVICES("Services", "SVC"),
    OTHER("Other");

    companion object {
        fun of(keyword: String): NotamSubject = entries.firstOrNull { keyword in it.keywords } ?: OTHER

        /** Keywords an FDC NOTAM may give after a location, AK..ROUTE or OI95 IAP */
        private val fdcKeywords = setOf(
            "IAP", "ODP", "SID", "STAR", "VFP", "CHART", "DATA", "ROUTE", "DVA", "AIRSPACE", "SPECIAL", "SECURITY", "LASER",
        )
        private val words = Regex("[A-Z0-9]+")

        /** An instrument procedure's NOTAM: AIRPORT, CITY, ST. then the procedure, perhaps after U.S. DOD */
        private val procedureHeading = Regex("^(?:U\\.S\\. DOD )?[^.]+, [A-Z]{2}\\.\\s")
        private val procedureWords =
            Regex("\\bAMDT\\b|\\bORIG\\b|DEPARTURE|ARRIVAL|TAKEOFF MINIMUMS|PROCEDURE NA")

        /** An airway's minimums: an ARTCC first, ZME. or ZAN ZAK., or V441 and an MEA or the like */
        private val airwayHeading = Regex("^(?:Z[A-Z]{2} ?)+\\.\\s")
        private val airwayMinimums = Regex("\\b[VJTQ]\\d+\\b.*\\b(?:MEA|MOCA|MRA|MCA)\\b")

        private val flightRestriction = Regex("\\bFLIGHT RESTRICTIONS?\\b")
        private val surveillance = Regex("\\b(?:ADS-B|ADS-R|TIS-B|FIS-B)\\b")
        private val satellites = Regex("\\b(?:GPS|GNSS|WAAS)\\b")

        /**
         * The subject of an FDC NOTAM whose text doesn't start with its
         * keyword, as NMS gives many: a keyword among its first words, after a
         * location (AK..ROUTE, OI95 IAP, MILFORD, MI..LASER); an instrument
         * procedure's, which starts with the airport, city and state; an
         * airway's minimums; a flight restriction; ADS-B services, as ICAO's Q-code CB has them
         * under communications; or GPS, as G has them under navaids. Null
         * when none of these.
         */
        fun ofFdcText(text: String): NotamSubject? {
            val first = words.findAll(text).take(FDC_KEYWORD_WORDS).map { it.value }.toList()
            first.forEachIndexed { i, word ->
                if (word in fdcKeywords) {
                    // A special instrument approach procedure: SPECIAL IAP
                    val keyword = if (word == "SPECIAL" && first.getOrNull(i + 1) == "IAP") "IAP" else word
                    return if (keyword == "LASER") AIRSPACE else of(keyword)
                }
            }
            val head = text.take(FDC_HEAD_LENGTH)
            return when {
                procedureHeading.containsMatchIn(text) || procedureWords.containsMatchIn(head) -> PROCEDURES
                airwayHeading.containsMatchIn(text) || airwayMinimums.containsMatchIn(head) -> PROCEDURES
                flightRestriction.containsMatchIn(head) -> AIRSPACE
                surveillance.containsMatchIn(head) -> COMMUNICATIONS
                satellites.containsMatchIn(head) -> NAVAIDS
                else -> null
            }
        }

        /** How far into an FDC NOTAM's text its keyword or its kind is looked for */
        private const val FDC_KEYWORD_WORDS = 6
        private const val FDC_HEAD_LENGTH = 200

        /**
         * The subject of a Q-code, from its second and third letters, MR in
         * QMRLC, as ICAO's Doc 8126 defines them; null when it doesn't say,
         * as with QXXXX, or isn't a Q-code.
         */
        fun ofQCode(qCode: String?): NotamSubject? {
            val code = QCode.of(qCode) ?: return null
            val [group, item] = code[1] to code[2]
            return when (group) {
                // Movement and landing area
                'M' -> when (item) {
                    'C', 'D', 'H', 'R', 'S', 'T', 'U', 'W' -> RUNWAYS
                    'G', 'K', 'N', 'O', 'P', 'X', 'Y' -> TAXIWAYS
                    'A', 'B', 'M' -> AERODROME
                    else -> null
                }
                // Lighting
                'L' -> when (item) {
                    'X', 'Y' -> TAXIWAYS
                    'B', 'D', 'G', 'R', 'W' -> AERODROME
                    in 'A'..'Z' -> RUNWAYS
                    else -> null
                }
                // Facilities and services
                'F' -> if (item == 'A' || item == 'H' || item == 'P') AERODROME else SERVICES
                // Airspace organisation, and its routes
                'A' -> if (item == 'N' || item == 'R') PROCEDURES else AIRSPACE
                // Restrictions and warnings
                'R', 'W' -> AIRSPACE
                // Air traffic services
                'S' -> SERVICES
                // Procedures
                'P' -> PROCEDURES
                // Communications and radar
                'C' -> COMMUNICATIONS
                // ILS and MLS, GNSS, and navaids
                'I', 'G', 'N' -> NAVAIDS
                // Other: obstacles and their lights, and the rest
                'O' -> if (item == 'B' || item == 'L') OBSTACLES else OTHER
                else -> null
            }
        }
    }
}

/** The Q-code, such as QMRLC: what a NOTAM is about, and what's become of it */
internal object QCode {
    /** [qCode] in capitals, or null when it isn't five letters starting with Q */
    fun of(qCode: String?): String? =
        qCode?.trim()?.uppercase()?.takeIf { it.length == 5 && it[0] == 'Q' && it.all { c -> c in 'A'..'Z' } }

    /** Its condition, the fourth and fifth letters, LC in QMRLC; null for XX */
    fun condition(qCode: String?): String? = of(qCode)?.substring(3)?.takeIf { it != "XX" }
}

/** The published period, before applying any schedule within it. */
enum class NotamTiming { IN_EFFECT, UPCOMING, ENDED }

/**
 * What's become of what a NOTAM is about, as a badge. Those [serious], what
 * it takes away, pilots look for first.
 */
enum class NotamRestriction(val label: String, val serious: Boolean) {
    // Not "Closed", which could read as the NOTAM being closed
    CLOSED("Closure", true),
    OUT_OF_SERVICE("Out of service", true),
    LIMITED("Limited", false),
    ACTIVE("Active", false),
    WORK_IN_PROGRESS("Work in progress", false);

    companion object {
        private val closed = Regex("(?<![A-Z0-9/])CLSD(?![A-Z0-9/])")
        private val outOfService = Regex("(?<![A-Z0-9/])(U/S|OTS|UNUSBL|UNUSABLE)(?![A-Z0-9/])")

        /** Conditions that say it's back to normal, for which the text isn't searched */
        private val normal = setOf("AK", "AL", "AO", "AF", "AX", "CC", "CD", "CN", "HV")

        /**
         * From the Q-code's condition when it gives one of these, else from
         * the words in [text], CLSD, U/S and the like; none when the Q-code
         * says it's back to normal.
         */
        fun of(qCode: String?, text: String): NotamRestriction? {
            val condition = QCode.condition(qCode)
            ofCondition(condition)?.let { return it }
            if (condition in normal) return null
            return when {
                closed.containsMatchIn(text) -> CLOSED
                outOfService.containsMatchIn(text) -> OUT_OF_SERVICE
                else -> null
            }
        }

        /** ICAO's conditions, from Doc 8126 */
        private fun ofCondition(condition: String?): NotamRestriction? = when (condition) {
            "LC" -> CLOSED
            // Unserviceable, not available, withdrawn, withdrawn for
            // maintenance, and on test, do not use
            "AS", "AU", "AW", "AC", "CT" -> OUT_OF_SERVICE
            // Limited to, closed to IFR, VFR or at night, prohibited to,
            // usable for a length or width, or not for those heavier than
            "LT", "LI", "LV", "LN", "LP", "LL", "LH" -> LIMITED
            "CA" -> ACTIVE
            "HW" -> WORK_IN_PROGRESS
            else -> null
        }
    }
}

enum class NotamChange(val label: String) { NEW("New"), MODIFIED("Modified") }

/** New and Modified are alternatives. With neither selected, include unchanged notices too. */
internal fun Set<NotamChange>.matchesChange(change: NotamChange?): Boolean =
    isEmpty() || change in this

/** A NOTAM as the screen shows it */
data class NotamItem(
    /** Tells NOTAMs apart, from one visit to the next */
    val key: String,
    val version: String,
    val identified: Boolean,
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
    /** [schedule] understood, to tell when it's active; null when it isn't, or there's none */
    val activity: NotamSchedule? = null,
    /** From the Q-line: I, V or IV, for IFR, VFR or both */
    val traffic: String? = null,
    /** From the Q-line: the lower and upper flight levels, 0 and 999 for all */
    val lowerFl: Int? = null,
    val upperFl: Int? = null,
    /** From the Q-line: the radius in NM of the area it covers */
    val radiusNm: Int? = null,
    /** The whole NOTAM in ICAO format, when it's given */
    val icaoText: String? = null,
    /** Where it is, to show on a map; none when that isn't known */
    val shapes: List<NotamShape> = emptyList(),
    /** A field condition report it gives, FICON, read */
    val fieldCondition: NotamFieldCondition? = null,
    /**
     * Not confirmed by the airport's management: (U) before its keyword, as
     * FAA Order JO 7930.2 §5-1-2 has Flight Service issue such information
     */
    val unverified: Boolean = false,
) {
    // Prepared with the facility feed off the UI thread. Never decode again while typing or scrolling.
    val decodedText = NotamPlainLanguage.decode(text)
    internal val searchText = listOfNotNull(number, icaoNumber, otherLocation, subject.title, text, icaoText, decodedText)
        .joinToString("\n") { it.notamSearchText() }
    internal val mapKey get() = key.takeIf { identified && shapes.isNotEmpty() }

    companion object {
        private val UNVERIFIED = Regex("^\\(U\\)\\s*")

        /** [notam], one of those at [location] */
        fun from(notam: Notam, location: String): NotamItem {
            val text = notam.text?.trim().orEmpty()
            val classification = notam.classification.orEmpty().trim()
            val number = notam.notamID.orEmpty().trim()
            val fdc = classification == "FDC"
            // Its keyword follows the (U) of unverified information
            val unverified = UNVERIFIED.containsMatchIn(text)
            val keywordText = text.replace(UNVERIFIED, "")
            return NotamItem(
                key = "$classification:$number",
                version = notam.fingerprint(),
                identified = classification.isNotEmpty() && number.isNotEmpty(),
                number = if (fdc && number.isNotEmpty()) "FDC $number" else number,
                icaoNumber = notam.xovernotamID?.trim()?.ifEmpty { null },
                otherLocation = notam.location?.takeIf { it != location },
                subject = NotamSubject.ofQCode(notam.selectionCode)
                    ?: NotamSubject.of(keywordText.substringBefore(' ').trim()).let {
                        // Many FDC NOTAMs give their keyword later, or none
                        if (it == NotamSubject.OTHER && fdc) NotamSubject.ofFdcText(keywordText) ?: it else it
                    },
                text = text,
                start = notam.effectiveStart?.toInstant(),
                end = notam.effectiveEnd?.toInstant(),
                estimatedEnd = notam.estimatedEnd == "Y",
                issued = notam.issued?.toInstant(),
                updated = notam.lastUpdated?.toInstant(),
                restriction = NotamRestriction.of(notam.selectionCode, text),
                schedule = NotamDisplay.schedule(notam.schedule),
                activity = NotamSchedule.parse(
                    NotamDisplay.schedule(notam.schedule), notam.effectiveStart?.toInstant(),
                    notam.effectiveEnd?.toInstant(), NotamGeometry.qLinePosition(notam.coordinates),
                ),
                traffic = notam.traffic?.trim()?.ifEmpty { null },
                lowerFl = notam.minimumFL,
                upperFl = notam.maximumFL,
                radiusNm = notam.radius,
                icaoText = notam.icaoText?.trim()?.ifEmpty { null },
                shapes = NotamGeometry.of(text, notam.coordinates, notam.radius),
                fieldCondition = NotamFieldCondition.parse(text),
                unverified = unverified,
            )
        }
    }
}

private val searchWhitespace = Regex("\\s+")

internal fun String.notamSearchText() = trim().replace(searchWhitespace, " ").uppercase()

/** How the screen lays NOTAMs out, and words their times. */
object NotamDisplay {
    private val utcFormat = DateTimeFormatter.ofPattern("d MMM HH:mm'Z'", Locale.US).withZone(ZoneOffset.UTC)
    private val utcFormatWithYear = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm'Z'", Locale.US).withZone(ZoneOffset.UTC)

    /**
     * [items] not yet ended. A copy kept on the device, or a screen left
     * open, may hold some that have.
     */
    fun current(items: List<NotamItem>, now: Instant): List<NotamItem> =
        items.filter { timing(it, now) != NotamTiming.ENDED }

    fun timing(item: NotamItem, now: Instant): NotamTiming = when {
        item.end != null && !item.end.isAfter(now) -> NotamTiming.ENDED
        item.start != null && item.start.isAfter(now) -> NotamTiming.UPCOMING
        else -> NotamTiming.IN_EFFECT
    }

    /**
     * [items] by subject, in the subjects' order, and in each, those in
     * effect first, what they close or put out of service first and then
     * the newest; then those to come, the soonest first.
     */
    fun arrange(items: List<NotamItem>, now: Instant): Map<NotamSubject, List<NotamItem>> =
        ordered(items, now).groupBy({ it.item.subject }, { it.item })

    /** Evaluate schedules before sorting. A comparison or query edit doesn't need another calendar lookup. */
    internal class Timed(val item: NotamItem, now: Instant) {
        val active = activeNow(item, now)
        val next = if (active) null else nextApplies(item, now)
    }

    internal fun ordered(items: List<NotamItem>, now: Instant): List<Timed> {
        val order = compareBy<Timed> { it.item.subject }
            .thenBy { !it.active }
            .thenBy { if (it.active && it.item.restriction?.serious == true) 0 else 1 }
            .thenComparator { a, b ->
                if (!a.active) compareValues(a.next, b.next) else compareValues(b.item.start, a.item.start)
            }
        return items.map { Timed(it, now) }.sortedWith(order)
    }

    /**
     * A key NOTAM as an airport's screen gives it, for a field condition
     * report its summary, RWY 27: 5/5/5, 20% compacted snow; else null, for
     * the NOTAM's own text
     */
    fun keyText(item: NotamItem): String? =
        item.fieldCondition?.let { f -> f.summary.takeIf { it.isNotEmpty() }?.let { "${f.surface}: $it" } }

    /**
     * When a field condition report was observed, for its NOTAM: Observed
     * 13 Dec 12:27Z, 10 h ago, in UTC or [zone], with until when it's not
     * monitored. Its conditions are left to the NOTAM's text, which says
     * them; its times there are bare YYMMDDhhmm.
     */
    fun fieldConditionObserved(item: NotamItem, zone: ZoneId?, now: Instant): String? {
        val f = item.fieldCondition ?: return null
        return f.observed?.let { at ->
            "Observed ${time(at, zone, now)}, ${age(at, now)}" +
                (f.notMonitoredUntil?.let { "; not monitored until ${time(it, zone, now)}" } ?: "")
        }
    }

    /** The subjects whose closures and outages an airport's screen shows */
    private val keySubjects = setOf(NotamSubject.RUNWAYS, NotamSubject.AERODROME, NotamSubject.NAVAIDS)

    /**
     * An outage of a sign's or a taxiway's lights, minor beside a closed
     * runway: RWY 04R HLDG PSN SIGN S SIDE LGT U/S
     */
    private val minorOutage = Regex("\\b(SIGNS?|HLDG PSN|TWY)\\b")

    /** A field condition report: RWY 27 FICON 5/5/5 … */
    private val fieldCondition = Regex("\\bFICON\\b")

    /** How soon a NOTAM yet to apply still counts as key */
    private val KEY_AHEAD: Duration = Duration.ofDays(1)

    /**
     * The NOTAMs that matter most at an airport, for its screen: closures and
     * outages of its runways, the aerodrome and its navaids, and runway field
     * conditions, that apply now or will within a day;
     * not outages of signs or taxiway lights.
     * Those that apply now come first, then closures, outages and field
     * conditions, in the subjects' order, the soonest to apply first.
     */
    fun keyNotams(items: List<NotamItem>, now: Instant): List<NotamItem> = current(items, now)
        .filter { it.subject in keySubjects }
        .filter { it.restriction?.serious == true || (it.subject == NotamSubject.RUNWAYS && fieldCondition.containsMatchIn(it.text)) }
        .filterNot { it.restriction == NotamRestriction.OUT_OF_SERVICE && minorOutage.containsMatchIn(it.text) }
        .filter { activeNow(it, now) || nextApplies(it, now)?.let { at -> Duration.between(now, at) <= KEY_AHEAD } == true }
        .sortedWith(
            compareBy<NotamItem> { if (activeNow(it, now)) 0 else 1 }
                // Closures, then outages, then field conditions
                .thenBy { it.restriction?.takeIf { r -> r.serious }?.ordinal ?: Int.MAX_VALUE }
                .thenBy { it.subject }
                .thenBy { nextApplies(it, now) ?: now }
        )

    fun upcoming(item: NotamItem, now: Instant) =
        !activeNow(item, now) && nextApplies(item, now) != null

    fun matches(item: NotamItem, query: String) = query.notamSearchText() in item.searchText

    /** When [item] next applies, if it doesn't now: its start, or its schedule's next window */
    private fun nextApplies(item: NotamItem, now: Instant): Instant? = when {
        timing(item, now) == NotamTiming.UPCOMING -> item.activity?.windowAt(now)?.start ?: item.start
        else -> item.activity?.windowAt(now)?.start?.takeIf { it.isAfter(now) }
    }

    /**
     * A key NOTAM's status, short, for an airport's screen: Active for 2 h,
     * Until 16 Dec 16:00Z, Permanent, or From 15 Dec 14:00Z, in UTC or [zone]
     */
    fun keyStatus(item: NotamItem, zone: ZoneId?, now: Instant): String {
        if (!activeNow(item, now)) return nextApplies(item, now)?.let { "From ${time(it, zone, now)}" } ?: "In effect"
        // Once in effect, a report's age matters more than when its NOTAM ends.
        item.fieldCondition?.observed?.let { return "Observed ${age(it, now)}" }
        item.activity?.windowAt(now)?.let { window ->
            return remainingTime(Duration.between(now, window.end))?.let { "Active for $it" }
                ?: "Active until ${time(window.end, zone, now)}"
        }
        val end = item.end ?: return "Permanent"
        expirationLabel(item, now)?.let { return it }
        val label = if (item.estimatedEnd) "Est. end" else "Until"
        return "$label ${time(end, zone, now)}"
    }

    /**
     * Whether [item] applies at [now]: in effect, and when it has a schedule
     * that's understood, within one of its times
     */
    fun activeNow(item: NotamItem, now: Instant): Boolean {
        if (timing(item, now) != NotamTiming.IN_EFFECT) return false
        val schedule = item.activity ?: return true
        return schedule.windowAt(now)?.contains(now) == true
    }

    /**
     * Starts in 3 h, Permanent or In effect; for one with a
     * schedule that's understood, Active for 2 h, or Next in 3 h
     */
    fun status(item: NotamItem, now: Instant): String = when {
        // An open map can outlive the notice that opened it.
        timing(item, now) == NotamTiming.ENDED -> if (item.estimatedEnd) "Est. end passed" else "Expired"
        item.schedule != null && item.activity == null -> "Check schedule"
        timing(item, now) == NotamTiming.UPCOMING ->
            remainingTime(Duration.between(now, item.start))?.let { "Starts in $it" } ?: "Upcoming"
        item.activity != null -> item.activity.windowAt(now).let { w ->
            when {
                w == null -> "Not active again"
                w.contains(now) -> remainingTime(Duration.between(now, w.end))?.let { "Active for $it" } ?: "Active"
                else -> remainingTime(Duration.between(now, w.start))?.let { "Next in $it" } ?: "Upcoming"
            }
        }
        item.end == null -> "Permanent"
        else -> "In effect"
    }

    /** Show final expiration separately from any recurring schedule. Keep shared text absolute. */
    fun expirationLabel(item: NotamItem, now: Instant): String? =
        expirationLabel(item.end, now, item.estimatedEnd)

    /** Compact elapsed age. Use remainingTime for future events. */
    fun duration(d: Duration): String = when {
        d < Duration.ofHours(1) -> "${maxOf(1, d.toMinutes())} min"
        d < Duration.ofDays(1) -> "${d.toHours()} h"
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

    fun previewLabel(at: Instant, zone: ZoneId?, live: Instant): String =
        "Preview · ${time(at, zone, live)}"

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

    /** Keep the source and its age together when the toolbar shortens the facility name. */
    fun subtitle(name: String?, fetchedAt: Instant?, now: Instant): String =
        listOfNotNull(name?.takeIf { it.isNotBlank() }, fetchedAt?.let { age(it, now) }).joinToString(SEPARATOR)

    const val SEPARATOR = " · "

    /**
     * Item D as pilots read it: NMS gives some as a description and the ICAO
     * form, Daily:1100-0001~DLY 1100-0001, of which this keeps DLY 1100-0001.
     */
    fun schedule(raw: String?): String? = raw?.substringAfter('~')?.trim()?.ifEmpty { null }

    /**
     * The schedule as shown, its times in UTC as item D gives them, and when
     * it's understood, the window now or next in UTC or [zone]: Schedule: DLY
     * 0900-1800Z, until 13 Dec 13:00 EST; or next 14 Dec 04:00 EST
     */
    fun scheduleText(item: NotamItem, zone: ZoneId?, now: Instant): String? {
        val schedule = item.schedule ?: return null
        val window = item.activity?.windowAt(now) ?: return "Schedule: $schedule"
        // Its clock times are UTC; sunrise and sunset need no zone
        val utc = if (Regex("\\d{4}").containsMatchIn(schedule)) "Schedule: $schedule UTC" else "Schedule: $schedule"
        return if (window.contains(now)) "$utc, until ${time(window.end, zone, now)}"
        else "$utc, next ${time(window.start, zone, now)}"
    }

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
}
