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

package com.nadmm.airports.afd.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import com.nadmm.airports.afd.AirportRunway
import com.nadmm.airports.afd.RunwayEnds
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val FEET_PER_DEGREE = 365_221.0
private val parallelThreshold = cos(Math.toRadians(3.0)).toFloat()

internal const val RUNWAY_WIDTH = 1.5f
internal const val RUNWAY_BORDER = 1.75f
private const val MIN_RUNWAY_GAP = 1f
private const val PAIR_HALF_LENGTH = 6.5f

/** A north-up line in marker dp. All strokes at a field use the same length scale. */
internal data class RunwayStroke(
    val direction: Offset, val center: Offset, val halfLength: Float,
) {
    fun diagramClearance(point: Offset): Float {
        val delta = point - center
        return maxOf(
            abs(delta.dot(direction.right)) - RUNWAY_WIDTH / 2,
            abs(delta.dot(direction)) - halfLength,
        ) - RUNWAY_BORDER
    }
}

private fun Offset.dot(other: Offset) = x * other.x + y * other.y
private val Offset.right get() = Offset(-y, x)

internal fun runwayDirection(heading: Int): Offset {
    val angle = Math.toRadians(heading.toDouble())
    return Offset(sin(angle).toFloat(), -cos(angle).toFloat())
}

private data class Axis(val direction: Offset, val feet: Int, val midpoint: Offset = Offset.Unspecified) {
    val half get() = direction * (feet / 2f)
    fun parallel(other: Axis) = abs(direction.dot(other.direction)) >= parallelThreshold
}

internal data class RunwayPattern(val lines: List<RunwayStroke> = emptyList(), val diagram: Boolean = false)

internal fun runwayPattern(land: List<AirportRunway>, longestHard: Int): RunwayPattern {
    if (longestHard < 1500) return RunwayPattern()
    // The designators order lanes only in catalogs without positions. Never use them as headings.
    val byLane = compareBy<AirportRunway>({ it.id.take(2) }, { "LCR".indexOf(it.id.getOrNull(2) ?: ' ') }, { it.id })
    val sorted = land.sortedWith(byLane)
    val origin = sorted.firstNotNullOfOrNull { it.ends }
    val groups = mutableListOf<MutableList<Axis>>()
    for (runway in sorted) {
        val axis = runway.axis(origin) ?: continue
        val group = groups.firstOrNull { it.first().parallel(axis) }
        if (group == null) groups.add(mutableListOf(axis)) else group.add(axis)
    }
    if (groups.isEmpty()) return RunwayPattern()
    // The catalog has no chart depiction flag. A disk fits two runways, including parallels.
    val count = groups.sumOf { it.size }
    val diagram = longestHard >= 8070 || count >= 3
    val lines = if (count > 1 && groups.all { group -> group.all { it.midpoint.isSpecified } }) {
        positioned(groups, diagram)
    } else {
        val halfLength = when {
            diagram -> 8.5f
            count == 2 -> PAIR_HALF_LENGTH
            else -> 5.8f
        }
        schematic(groups, halfLength)
    }
    return RunwayPattern(lines.flatMap(::separateParallels), diagram)
}

/** Project both physical ends onto one east/south plane in feet, keeping the published length. */
private fun AirportRunway.axis(origin: RunwayEnds?): Axis? {
    if (origin != null && ends != null) {
        val longitudeScale = cos(Math.toRadians(origin.baseLat))
        fun project(lat: Double, lon: Double) = Offset(
            (Math.IEEEremainder(lon - origin.baseLon, 360.0) * longitudeScale * FEET_PER_DEGREE).toFloat(),
            ((origin.baseLat - lat) * FEET_PER_DEGREE).toFloat(),
        )
        val start = project(ends.baseLat, ends.baseLon)
        val end = project(ends.reciprocalLat, ends.reciprocalLon)
        val vector = end - start
        val distance = vector.getDistance()
        if (distance > 0f) return Axis(vector / distance, lengthFeet, (start + end) / 2f)
    }
    return trueHeading?.takeIf { it in 1..360 }?.let { Axis(runwayDirection(it), lengthFeet) }
}

private fun positioned(groups: List<List<Axis>>, diagram: Boolean): List<List<RunwayStroke>> {
    val ends = groups.flatten().flatMap { listOf(it.midpoint - it.half, it.midpoint + it.half) }
    val center = Offset(
        (ends.minOf { it.x } + ends.maxOf { it.x }) / 2,
        (ends.minOf { it.y } + ends.maxOf { it.y }) / 2,
    )
    val scale = (if (diagram) 9f else PAIR_HALF_LENGTH) / ends.maxOf { (it - center).getDistance() }
    return groups.map { group ->
        group.map { axis ->
            RunwayStroke(axis.direction, (axis.midpoint - center) * scale, axis.feet * scale / 2)
        }
    }
}

/** Older catalogs supply bearings but no coordinates. Separate parallel axes in runway ID order. */
private fun schematic(groups: List<List<Axis>>, halfLength: Float): List<List<RunwayStroke>> {
    val longest = groups.maxOf { group -> group.maxOf { it.feet } }
    val scale = halfLength / longest
    return groups.map { group ->
        val spacing = minOf(6f, 10f / (group.size - 1).coerceAtLeast(1))
        group.mapIndexed { index, runway ->
            val lane = (index - (group.size - 1) / 2f) * spacing
            val midpoint = if (lane == 0f) Offset.Zero else group.first().direction.right * lane
            RunwayStroke(runway.direction, midpoint, runway.feet * scale)
        }
    }
}

/** Spread close runways across their common heading, keeping lengths and longitudinal stagger. */
private fun separateParallels(group: List<RunwayStroke>): List<RunwayStroke> {
    if (group.size < 2) return group
    val across = group.first().direction.right
    val lines = group.sortedBy { it.center.dot(across) }
    val centers = FloatArray(lines.size) { lines[it].center.dot(across) }
    // Account for the ends too when the bearings differ by a few degrees.
    val extents = FloatArray(lines.size) {
        val line = lines[it]
        line.halfLength * abs(line.direction.dot(across)) +
            RUNWAY_WIDTH / 2 * abs(line.direction.right.dot(across))
    }
    // Average both passes so neither side of a close pair is pinned in place.
    val forward = centers.copyOf()
    val backward = centers.copyOf()
    for (i in 1..lines.lastIndex) {
        forward[i] = maxOf(centers[i], forward[i - 1] + extents[i - 1] + MIN_RUNWAY_GAP + extents[i])
    }
    for (i in lines.lastIndex - 1 downTo 0) {
        backward[i] = minOf(centers[i], backward[i + 1] - extents[i + 1] - MIN_RUNWAY_GAP - extents[i])
    }
    return lines.mapIndexed { i, line ->
        val shift = (forward[i] + backward[i]) / 2 - centers[i]
        line.copy(center = line.center + across * shift)
    }
}
