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

import com.nadmm.airports.notams.NotamPlainLanguage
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

internal fun Tfr.countdown(now: Long): String? = timingAt(now).countdown(now)

internal fun TfrTiming.countdown(now: Long): String? = when (status) {
    TfrStatus.UPCOMING -> "Starts in ${remainingTime(Duration.ofMillis(start - now))}"
    TfrStatus.ACTIVE -> expirationLabel(
        end.takeUnless { it == Long.MAX_VALUE }?.let(Instant::ofEpochMilli),
        Instant.ofEpochMilli(now),
    )
    TfrStatus.CHECK, TfrStatus.EXPIRED -> null
}

internal fun String?.noticeText(): String? = this?.replace("\\n", "\n")?.takeIf { it.isNotBlank() }

// Only the opening heading can end in "...". Keep later sentences and multipart references.
private val fdcHeading = Regex(
    """^\s*!FDC\s+(\d+/\d+)(?=\s|$)(?:[^.!?\r\n]*\.{3,})?\s*""",
    RegexOption.IGNORE_CASE,
)

private val tfrIdentifiers = Regex(
    """\([A-Z]{2,}\)|(?:https?://|www\.)\S+""" + // Acronyms in definitions and web addresses
        """|\b[A-Z]{2}(?:,\s*[A-Z]{2})*(?=\.\.)""" + // State codes such as AZ,NM,TX.. in a heading
        """|(?<!\d )\bPCT\b""", // Potomac TRACON, unless this is a percentage such as 50 PCT
    RegexOption.IGNORE_CASE,
)

private fun String.decodeNotice(notamId: String?): String? {
    val notice = joinTfrParts(notamId)
    // A remaining footer means the transmission could not be joined. Keep its first part label too.
    val heading = fdcHeading.find(notice)?.takeIf { it.groupValues[1] == notamId && "END PART" !in notice }
    val body = if (heading == null) notice else notice.drop(heading.value.length)
    return body.takeIf { it.isNotBlank() }?.let { NotamPlainLanguage.decode(it, tfrIdentifiers) }
}

internal class TfrDetailText(tfr: Tfr) {
    val original = tfr.text.noticeText()
    private val instructions = tfr.instructions.mapNotNull { it.noticeText() }
    val restrictions = listOfNotNull(tfr.restriction.noticeText()) + instructions

    // A general restriction can be present even when the instructions exist only in the NOTAM.
    val decoded = if (instructions.isEmpty()) original?.decodeNotice(tfr.notamId) else null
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
