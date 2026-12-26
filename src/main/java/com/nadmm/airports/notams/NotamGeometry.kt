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

import com.nadmm.airports.utils.longitudeBounds
import java.io.Serializable
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A position, in degrees, north and east positive */
data class NotamPosition(val latitude: Double, val longitude: Double) : Serializable

/** Part of where a NOTAM is, to draw on a map */
sealed interface NotamShape : Serializable {
    /** Every position it names, to fit the map to */
    val positions: List<NotamPosition>

    /** Within [radiusNm] of [center], such as a drone area or the Q-line's */
    data class Circle(val center: NotamPosition, val radiusNm: Double) : NotamShape {
        override val positions get() = listOf(center)
    }

    /** Within the area the [corners] outline */
    data class Area(val corners: List<NotamPosition>) : NotamShape {
        override val positions get() = corners
    }

    /** Along a line through [points], such as a corridor */
    data class Line(val points: List<NotamPosition>) : NotamShape {
        override val positions get() = points
    }

    /** At a point, such as an obstacle */
    data class Point(val position: NotamPosition) : NotamShape {
        override val positions get() = listOf(position)
    }
}

/** A point a NOTAM may be measured from: an airport, or a navaid such as HLN VORTAC */
data class NotamReference(val name: String, val position: NotamPosition, val airport: Boolean) : Serializable

/**
 * What a NOTAM's text says it's measured from, as (2.76NM SW HLN) after a
 * [position]: [distanceNm] from the airport or navaid [ident]
 */
data class StatedReference(val position: NotamPosition, val distanceNm: Double, val ident: String) : Serializable

/**
 * Where a NOTAM is. For US NOTAMs the Q-line usually gives only the
 * airport's position and 5 NM, so its text, where an obstacle, a drone area
 * or an airspace is given precisely, comes first.
 */
object NotamGeometry {
    /** 381759.60N0902415.30W or 395714N 0824240W: degrees, minutes and seconds */
    private val position = Regex(
        "(?<![0-9.])(\\d{2})(\\d{2})(\\d{2}(?:\\.\\d+)?)([NS]) ?(\\d{3})(\\d{2})(\\d{2}(?:\\.\\d+)?)([EW])(?![0-9A-Z])",
    )

    /**
     * A circle's radius just before its center: 6.5NM RADIUS OF, .25NM RADIUS
     * OF, 3 NAUTICAL MILE RADIUS OF; or abroad, CIRCLE RADIUS 2000M AROUND,
     * RADIUS 1KM CENTRE.
     */
    private val radius = listOf(
        Regex("(?<![0-9.])(\\d*\\.?\\d+) ?(NM|NAUTICAL MILES?|KM|M) RADIUS(?: OF| AROUND| AT)?\\s*$"),
        Regex("RADIUS (\\d*\\.?\\d+) ?(NM|NAUTICAL MILES?|KM|M) (?:OF|AROUND|CENTRE|CENTER|CENTRED ON|CENTERED ON)\\s*$"),
    )

    /** What joins the positions of an outline or line: TO or a dash, after any (7.8NM WSW ELP) */
    private val joiner = Regex("^\\s*(?:\\([^)]*\\))?\\s*(?:TO|-)\\s*$")

    /** Only commas, semicolons or spaces between positions, which may be a list or an outline */
    private val looseJoiner = Regex("^\\s*(?:\\([^)]*\\))?[\\s,;]*$")

    /** Said before the positions of a line rather than an outline */
    private val line = Regex("\\bLINE\\b|EITHER SIDE")

    /** How far back to look for [radius] or [line] */
    private const val LOOK_BACK = 60

    /** The Q-line's position, 3902N08440W */
    private val qPosition = Regex("^(\\d{2})(\\d{2})([NS])(\\d{3})(\\d{2})([EW])$")

    /** The Q-line's usual radius, which says nothing more than near the airport */
    private const val USUAL_RADIUS_NM = 5

    /** Larger than this, the Q-line covers a whole region, not a place */
    private const val MAX_RADIUS_NM = 998

    /** How far from the location asked about it's still worth showing that too, in NM */
    private const val NEAR_NM = 30.0

    private const val EARTH_RADIUS_NM = 3440.065

    /**
     * From [text], as issued: a circle about each position after "NM RADIUS
     * OF"; positions joined by TO or a dash as a line when "LINE" comes just
     * before them, else as an area when there are three or more; and each
     * other position as a point. Without positions, the Q-line's circle, from
     * [qCoordinates] and [qRadius], when its radius isn't the usual 5 NM.
     */
    fun of(text: String, qCoordinates: String?, qRadius: Int?): List<NotamShape> {
        val found = position.findAll(text).mapNotNull { m -> toPosition(m)?.let { m.range to it } }.toList()
        val shapes = ArrayList<NotamShape>()
        // Runs of positions joined by TO or a dash, or by commas, semicolons or spaces
        var run = ArrayList<Pair<IntRange, NotamPosition>>()
        var joined = false
        fun endRun() {
            if (run.isEmpty()) return
            val start = run.first().first.first
            val points = run.map { it.second }
            // An outline ends where it began
            val closed = points.size >= 4 && points.first() == points.last()
            val open = if (closed) points.dropLast(1) else points
            when {
                open.size == 1 -> shapes += NotamShape.Point(open[0])
                closed -> shapes += NotamShape.Area(open)
                // A list of places, such as obstacles
                !joined -> open.forEach { shapes += NotamShape.Point(it) }
                line.containsMatchIn(lookBack(text, start)) || open.size == 2 -> shapes += NotamShape.Line(open)
                else -> shapes += NotamShape.Area(open)
            }
            run = ArrayList()
            joined = false
        }
        for ((range, pos) in found) {
            val r = radiusNm(lookBack(text, range.first))
            if (r != null) {
                endRun()
                shapes += NotamShape.Circle(pos, r)
                continue
            }
            val previous = run.lastOrNull()
            if (previous != null) {
                val between = text.substring(previous.first.last + 1, range.first)
                when {
                    joiner.matches(between) -> joined = true
                    !looseJoiner.matches(between) -> endRun()
                }
            }
            run += range to pos
        }
        endRun()
        if (shapes.isNotEmpty()) return shapes.distinct()

        val center = qLinePosition(qCoordinates) ?: return emptyList()
        val r = qRadius?.takeIf { it in 1..MAX_RADIUS_NM && it != USUAL_RADIUS_NM } ?: return emptyList()
        return listOf(NotamShape.Circle(center, r.toDouble()))
    }

    /** 1126FT (999FT AGL), or 1900.9FT (291.0FT AGL): an obstacle's heights MSL and AGL */
    private val heights = Regex("(?<![0-9.])(\\d+(?:\\.\\d+)?) ?FT \\((\\d+(?:\\.\\d+)?) ?FT AGL\\)")

    /** An obstacle's heights in feet, MSL then AGL, from its NOTAM's [text], when it gives both */
    fun obstacleHeights(text: String): Pair<Int, Int>? {
        val m = heights.find(text) ?: return null
        val msl = m.groupValues[1].toDoubleOrNull() ?: return null
        val agl = m.groupValues[2].toDoubleOrNull() ?: return null
        return Math.round(msl).toInt() to Math.round(agl).toInt()
    }

    /** (2.76NM SW HLN) or (0.29NM E LIT): how far, which way, and from what */
    private val stated = Regex("\\((\\d*\\.?\\d+) ?NM ([NSEW]{1,3}) ([A-Z0-9]{2,5})\\)")

    /**
     * What [text] says its first position is measured from, in the note after
     * it, (2.76NM SW HLN), or null when it doesn't say
     */
    fun statedReference(text: String): StatedReference? {
        val note = stated.find(text) ?: return null
        // The position the note follows
        val match = position.findAll(text.substring(0, note.range.first)).lastOrNull() ?: return null
        val at = toPosition(match) ?: return null
        val nm = note.groupValues[1].toDoubleOrNull()?.takeIf { it > 0 } ?: return null
        return StatedReference(at, nm, note.groupValues[3])
    }

    /** How closely a point's distance must match what a NOTAM states: 5%, at least this */
    private const val STATED_TOLERANCE_NM = 0.15

    /**
     * Of [candidates], those named as [stated] names them, the one at the
     * distance it states: an airport first when both it and a navaid are,
     * as at a field with a navaid on it; else the closest match. Null when
     * none is, within 5% or [STATED_TOLERANCE_NM].
     */
    fun matchReference(stated: StatedReference, candidates: List<NotamReference>): NotamReference? {
        val tolerance = maxOf(STATED_TOLERANCE_NM, stated.distanceNm * 0.05)
        val matches = candidates
            .map { it to abs(distanceNm(it.position, stated.position) - stated.distanceNm) }
            .filter { it.second <= tolerance }
        return (matches.filter { it.first.airport }.ifEmpty { matches }).minByOrNull { it.second }?.first
    }

    /** The Q-line's position, 3902N08440W, or null */
    fun qLinePosition(qCoordinates: String?): NotamPosition? =
        qCoordinates?.trim()?.let { qPosition.find(it) }?.let { m ->
            val [latD, latM, ns, lonD, lonM, ew] = m.destructured
            position(latD.toDouble(), latM.toDouble(), 0.0, ns, lonD.toDouble(), lonM.toDouble(), 0.0, ew)
        }

    /** Whether [reference] is within [NEAR_NM] of the [middle] of the [shapes] */
    fun near(reference: NotamPosition, shapes: List<NotamShape>): Boolean {
        val middle = middle(shapes) ?: return false
        return distanceNm(reference, middle) <= NEAR_NM
    }

    /**
     * Where the [shapes] are, to measure to: the average of their positions,
     * so a point's position, a circle's center, or the middle of an area or
     * line; null for none.
     */
    fun middle(shapes: List<NotamShape>): NotamPosition? {
        val positions = shapes.flatMap { it.positions }
        if (positions.isEmpty()) return null
        return NotamPosition(positions.map { it.latitude }.average(), meanLongitude(positions.map { it.longitude }))
    }

    /** Average offsets from the first point so a short line across the date line stays near 180°. */
    internal fun meanLongitude(longitudes: List<Double>): Double {
        val first = longitudes.first()
        return wrap(first + longitudes.map { wrap(it - first) }.average())
    }

    /** Equal east and west mean the whole world to osmdroid. Give even a lone point a local extent. */
    internal fun mapLongitudes(longitudes: List<Double>, minimumSpan: Double): Pair<Double, Double> {
        val [west, east] = longitudeBounds(longitudes)
        val span = if (east >= west) east - west else east + 360 - west
        val padding = (minimumSpan - span).coerceAtLeast(0.0) / 2
        return wrap(west - padding) to wrap(east + padding)
    }

    private fun wrap(degrees: Double): Double = when {
        degrees < -180 -> degrees + 360
        degrees > 180 -> degrees - 360
        else -> degrees
    }

    /** The initial true bearing from [a] to [b], in degrees from 0 to 360 */
    fun bearing(a: NotamPosition, b: NotamPosition): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** The great-circle distance between [a] and [b], in NM */
    fun distanceNm(a: NotamPosition, b: NotamPosition): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2) * sin(dLat / 2) + cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * asin(sqrt(h)) * EARTH_RADIUS_NM
    }

    /** The radius said at the end of [before], in NM, if any */
    private fun radiusNm(before: String): Double? {
        val m = radius.firstNotNullOfOrNull { it.find(before) } ?: return null
        val value = m.groupValues[1].toDoubleOrNull()?.takeIf { it > 0 } ?: return null
        return when (m.groupValues[2]) {
            "KM" -> value / KM_PER_NM
            "M" -> value / KM_PER_NM / 1000
            else -> value
        }
    }

    private const val KM_PER_NM = 1.852

    private fun lookBack(text: String, end: Int) = text.substring(maxOf(0, end - LOOK_BACK), end)

    private fun toPosition(match: MatchResult): NotamPosition? {
        val [latD, latM, latS, ns, lonD, lonM, lonS, ew] = match.destructured
        return position(
            latD.toDouble(), latM.toDouble(), latS.toDouble(), ns,
            lonD.toDouble(), lonM.toDouble(), lonS.toDouble(), ew,
        )
    }

    /** Null when the parts can't be a position */
    private fun position(
        latD: Double, latM: Double, latS: Double, ns: String,
        lonD: Double, lonM: Double, lonS: Double, ew: String,
    ): NotamPosition? {
        if (latM >= 60 || latS >= 60 || lonM >= 60 || lonS >= 60) return null
        val lat = latD + latM / 60 + latS / 3600
        val lon = lonD + lonM / 60 + lonS / 3600
        if (lat > 90 || lon > 180) return null
        return NotamPosition(if (ns == "S") -lat else lat, if (ew == "W") -lon else lon)
    }
}
