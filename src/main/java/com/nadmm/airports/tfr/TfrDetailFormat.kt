/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrAreaPart
import com.nadmm.airports.tfr.TfrList.TfrVertex
import com.nadmm.airports.tfr.TfrList.TfrVertexType
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.utils.expirationLabel
import com.nadmm.airports.utils.remainingTime
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val previewFormat = DateTimeFormatter.ofPattern("MMM d, yyyy HH:mm z", Locale.US)

/** Use the zone abbreviation on the selected date, which can differ from today's. */
internal fun previewLabel(at: Long, zone: ZoneId): String =
    "Preview · " + previewFormat.format(Instant.ofEpochMilli(at).atZone(zone))

internal val Tfr.displayName: String?
    get() = name?.takeIf { it.isNotBlank() && it != notamId }

internal val TfrRow.distance: String?
    get() = nearby?.let {
        when {
            it.distanceNm > 0 -> "%.1f NM %s".format(
                it.distanceNm, GeoUtils.getCardinalDirection(it.bearing.toFloat()),
            )
            it.origin == TfrOrigin.AIRPORT -> "Over airport"
            else -> "Over your location"
        }
    }

internal data class TfrDetailScope(val label: String, val hit: TfrHit)

internal data class TfrDetailContext(
    val distance: String? = null, val scopes: List<TfrDetailScope> = emptyList(),
)

/** The notice stays open after a footprint expires. Only describe locations that still match.
 * The point under the user's finger can be a smaller subset of the airport's 50 NM results. */
internal fun TfrListState.detailContext(tfr: Tfr, airport: String?, pick: TfrPick?): TfrDetailContext {
    val eligible = rows ?: return TfrDetailContext()
    val row = eligible.singleOrNull { it.tfr === tfr } ?: return TfrDetailContext()
    val nearby = row.airportShapes?.let { TfrHit(row, it) }
    val distance = when {
        airport == null || nearby == null -> null
        row.nearby?.distanceNm == 0.0 -> "Over $airport"
        else -> "${row.distance} of $airport"
    }
    val selected = pick?.takeIf { it.current.row.tfr === tfr }?.let {
        if (it.validAt(eligible, now)) it.current else it.save().resolve(eligible, now)?.current
    }?.takeIf { it.isPartial }
    val scopes = buildList {
        val same = selected != null && nearby?.shapes?.toSet() == selected.shapes.toSet()
        if (airport != null && nearby?.isPartial == true && !same && nearby.timingAt(now) != tfr.timingAt(now)) {
            add(TfrDetailScope("Near $airport", nearby))
        }
        if (selected != null) {
            val label = if (same && airport != null) "At selected point near $airport" else "At selected point"
            add(TfrDetailScope(label, selected))
        }
    }
    return TfrDetailContext(distance, scopes)
}

/** Different boundaries can round to the same countdown. Use the actual transition for a
 * narrower area, including the time zone abbreviation in effect on that date. */
internal fun TfrTiming.distinctBoundary(whole: TfrTiming, zone: ZoneId): String? {
    fun time(at: Long) = previewFormat.format(Instant.ofEpochMilli(at).atZone(zone))
    return when {
        status == TfrStatus.ACTIVE && end != Long.MAX_VALUE && end != whole.end -> "Ends ${time(end)}"
        status == TfrStatus.UPCOMING && start != Long.MIN_VALUE && start != whole.start -> "Starts ${time(start)}"
        else -> null
    }
}

internal fun Tfr.countdown(now: Long): String? = timingAt(now).countdown(now)

internal fun TfrTiming.countdown(now: Long): String? = when (status) {
    TfrStatus.UPCOMING -> remainingTime(Duration.ofMillis(start - now))?.let { "Starts in $it" }
    TfrStatus.ACTIVE -> expirationLabel(
        end.takeUnless { it == Long.MAX_VALUE }?.let(Instant::ofEpochMilli),
        Instant.ofEpochMilli(now),
    )
    TfrStatus.CHECK, TfrStatus.EXPIRED -> null
}

internal class TfrDetailText(tfr: Tfr) {
    val original = tfr.text.noticeText()
    val restrictions = listOfNotNull(tfr.restriction.noticeText()) + tfr.additionalInstructions
    val decoded = tfr.decodedText?.operatingRestrictions(tfr)?.withoutEffectiveRange(tfr)
}

/** Prepare the decoded body once, off the UI thread. The summary is always the first list item. */
internal class TfrDetailContent(val tfr: Tfr) {
    val version = tfr.selectionVersion
    val text = TfrDetailText(tfr)
    val paragraphs = text.decoded?.tfrParagraphs().orEmpty()
    val schedules = tfr.schedules()
    val mappedAreas = tfr.shapes.linkedAreas().toSet()
    val hasRestrictions = text.restrictions.isNotEmpty() || paragraphs.isNotEmpty()
    val areaHeading = if (hasRestrictions) 2 else 1
    val firstArea = areaHeading + 1

    fun originalIndex(separateInformation: Boolean): Int {
        val afterAreas = if (tfr.areas.isEmpty()) areaHeading else firstArea + tfr.areas.size
        return if (separateInformation) afterAreas + 1 else afterAreas
    }
}

private val faaMinute = DateTimeFormatter.ofPattern("yyMMddHHmm", Locale.US).withZone(ZoneOffset.UTC)
private val validityFooter = Regex("""(?<!\S)(\d{10})-(\d{10}|PERMANENT)\s*$""")

// The FAA footer is always UTC, even when the Effective field uses local time.
private fun String.withoutEffectiveRange(tfr: Tfr): String? {
    if (tfr.activeTime == Long.MAX_VALUE || tfr.invalidTimes) return this
    val footer = validityFooter.find(this) ?: return this
    val [start, end] = footer.destructured
    if (start != faaMinute.format(Instant.ofEpochMilli(tfr.activeTime))) return this
    val expiry = if (tfr.expireTime == Long.MAX_VALUE) "PERMANENT"
        else faaMinute.format(Instant.ofEpochMilli(tfr.expireTime))
    if (end != expiry) return this
    return take(footer.range.first).trimEnd().ifEmpty { null }
}

internal val TfrAreaPart.circle: TfrVertex?
    get() = vertices.singleOrNull()?.takeIf { it.type == TfrVertexType.CIRCLE }

/** The FAA sometimes omits the closing point. Keep vertices and intervening arcs in order. */
internal fun TfrAreaPart.closedBoundary(): List<TfrVertex> {
    val origin = vertices.firstOrNull() ?: return emptyList()
    if (vertices.size == 1 || origin.type != TfrVertexType.POINT) return vertices
    val last = vertices.last()
    val closed = last.type == TfrVertexType.POINT &&
        abs(last.latitude - origin.latitude) <= 1e-4 && abs(last.longitude - origin.longitude) <= 1e-4
    return if (closed) vertices else vertices + origin
}
