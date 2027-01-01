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
internal const val RUNWAY_BORDER = 2.5f
private const val PARALLEL_GAP = 1.5f
private const val RUNWAY_FEET_PER_DP = 600f
private const val MIN_LONGEST_BAR = 4f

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
    val axes = groups.flatten()
    val diagram = longestHard >= 8070 || axes.size >= 3
    val longest = axes.maxOf { it.feet }
    val positioned = axes.size > 1 && axes.all { it.midpoint.isSpecified }
    val ends = if (positioned) axes.flatMap { listOf(it.midpoint - it.half, it.midpoint + it.half) } else emptyList()
    val center = if (positioned) Offset(
        (ends.minOf { it.x } + ends.maxOf { it.x }) / 2,
        (ends.minOf { it.y } + ends.maxOf { it.y }) / 2,
    ) else Offset.Zero

    // Use the same scale across airports unless a whole pattern needs help fitting or staying legible.
    // Fit the full disk range and 11,000 ft diagrams at the same scale, even without coordinates.
    val radius = if (diagram) 9.5f else 6.75f
    val reach = ends.maxOfOrNull { (it - center).getDistance() } ?: (longest / 2f)
    val scale = minOf(radius / reach, maxOf(1f / RUNWAY_FEET_PER_DP, MIN_LONGEST_BAR / longest))
    val lines = groups.flatMap { group ->
        val strokes = group.map { axis ->
            val offset = if (positioned) (axis.midpoint - center) * scale else Offset.Zero
            RunwayStroke(axis.direction, offset, axis.feet * scale / 2)
        }
        spaceParallels(strokes)
    }
    return RunwayPattern(lines, diagram)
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

/** Keep the gap constant from end to end, preserving lane order, lengths and stagger. */
private fun spaceParallels(group: List<RunwayStroke>): List<RunwayStroke> {
    if (group.size < 2) return group
    // Small bearing differences would taper the gap. Use the longest runway's axis for the group.
    val longest = group.maxBy { it.halfLength }.direction
    val along = if (longest.dot(group.first().direction) < 0) -longest else longest
    val across = along.right
    val lines = group.sortedBy { it.center.dot(across) }
    val midpoint = (lines.first().center + lines.last().center).dot(across) / 2
    return lines.mapIndexed { index, line ->
        val position = midpoint + (index - lines.lastIndex / 2f) * (RUNWAY_WIDTH + PARALLEL_GAP)
        line.copy(
            direction = if (line.direction.dot(along) < 0) -along else along,
            center = line.center + across * (position - line.center.dot(across)),
        )
    }
}
