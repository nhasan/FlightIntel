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
package com.nadmm.airports.tfr

import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.tfr.TfrList.TfrVertex

private val areaStart = Regex("""\bWITHIN\s+AN\s+AREA\s+DEFINED\s+AS\s+""")
private const val POSITION = """(\d{6}[NS])\s*/?\s*(\d{6,7}[EW])"""
private val coordinate = Regex("""\b$POSITION\b""")
private val hazardHeading = Regex(
    """^[A-Z]{3,4}\s+[A-Z]{2}\.\.AIRSPACE [A-Z0-9 ,'-]+\.\.TEMPORARY FLIGHT RESTRICTIONS?\.?\s+""" +
        """PURSUANT TO 14 CFR SECTION 91\.137\(A\)\(\d\),?\s+([^.]+)$""",
)

// The FAA sometimes ends a polygon with "POINT OF ORIGIN." before the altitude.
private val sentenceEnd = Regex("""\.(?!\s+\d+FT\b)\s+""")
// Don't swallow a rule or a warning attached to the altitude without a period.
private val areaWord = Regex("""\b[A-Z]+\b""")
private val areaVocabulary = setOf(
    "A", "AN", "AREA", "DEFINED", "AS", "EXCLUDING", "RADIUS", "OF", "TO", "THE", "POINT", "ORIGIN",
    "THEN", "CLOCKWISE", "COUNTERCLOCKWISE", "ON", "ARC", "CENTERED", "NAUTICAL", "MILES",
    "SURFACE", "FEET", "MEAN", "SEA", "LEVEL", "ABOVE", "GROUND", "EFFECTIVE", "IMMEDIATELY", "UNTIL",
    "FURTHER", "NOTICE", "UTC", "LOCAL", "DAILY", "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY",
    "FRIDAY", "SATURDAY", "SUNDAY",
)
private val surfaceCircle = Regex(
    """(\d+(?:\.\d+)?)NM RADIUS OF $POSITION(?:\s+\([A-Z0-9.]+\))?\s+""" +
        """SURFACE-(\d+)FT ABOVE GROUND LEVEL\.?\s+""",
)

// Only omit positions that Affected areas actually displays, rounded to the same second.
// Some western longitudes omit the leading zero, e.g. 970921W.
private fun MatchResult.position(): String {
    val [lat, lon] = destructured
    return lat + lon.padStart(8, '0')
}

private fun TfrVertex.position() =
    TfrAreaFormat.formatCoordinates(latitude, longitude).filter(Char::isLetterOrDigit)

private fun TfrArea.coversDescription(text: String): Boolean {
    if (areaWord.findAll(text).any { it.value !in areaVocabulary }) return false
    val positions = coordinate.findAll(text).map { it.position() }.toSet()
    if (positions.isEmpty()) return false
    val displayed = parts.flatMap { it.vertices }.mapTo(mutableSetOf()) { it.position() }
    return displayed.containsAll(positions)
}

// Without a separate FAA instruction there may be no punctuation between an area
// and its rules. Stop at a confirmed altitude, never at the next sentence.
private fun TfrArea.circleEnd(text: String, start: Int): Int? {
    val circle = parts.singleOrNull()?.takeUnless { it.excluded }?.circle ?: return null
    val match = surfaceCircle.matchAt(text, start) ?: return null
    val [radius, _, _, height] = match.destructured
    if (radius.toDoubleOrNull() != circle.radius || minAltitude?.feet != 0 ||
        maxAltitude?.type != TfrList.AltitudeType.AGL || height.toIntOrNull() != maxAltitude.feet
    ) return null
    return match.range.last + 1
}

// In speed limits and other rules the FAA may give both a coordinate and an
// equivalent named fix. Retain the distances, the fix and the rule together.
private val alternateFix = Regex(
    """(?<=OF )$POSITION\s+OR\s+(?=THE\s+(?:[A-Z]+ )*([A-Z]{3})(?: VOR/DME\b|(\d{3})(\d{3}(?:\.\d+)?)\b))""",
)

private fun TfrVertex.matchesFix(match: MatchResult): Boolean {
    val fix = fix ?: return false
    val [_, _, ident, bearing, distance] = match.destructured
    if (fix.ident != ident || position() != match.position()) return false
    return if (bearing.isEmpty()) fix.distance == 0.0 && fix.navaidType == "VOR/DME"
    else fix.bearing == bearing.toInt() && fix.distance == distance.toDouble()
}

internal fun String.operatingRestrictions(tfr: Tfr): String {
    if (tfr.areas.isEmpty()) return this
    val area = areaStart.find(this) ?: return alternateFix.replace(this) { match ->
        val knownFix = tfr.areas.any { card -> card.parts.any { it.circle?.matchesFix(match) == true } }
        if (knownFix) "" else match.value
    }
    val first = tfr.instructions.firstNotNullOfOrNull { it.noticeText() }
    var start = area.range.first
    for (card in tfr.areas) {
        val heading = areaStart.matchAt(this, start) ?: return this
        val from = heading.range.last + 1
        val end = if (first == null) {
            card.circleEnd(this, from) ?: return this
        } else {
            (sentenceEnd.find(this, from) ?: return this).range.last + 1
        }
        if (!card.coversDescription(substring(from, end))) return this
        start = end
    }
    val remaining = substring(start)
    if (first != null && !remaining.normalizedSearchText().startsWith(first.decodeNotice().normalizedSearchText())) {
        return this
    }
    val intro = take(area.range.first).trimEnd()
    val hazard = hazardHeading.matchEntire(intro)?.groupValues?.get(1)?.trimEnd(',')
    val prefix = when {
        hazard == null -> intro
        hazard in remaining -> ""
        else -> hazard
    }
    return if (prefix.isEmpty()) remaining else "$prefix\n\n$remaining"
}
