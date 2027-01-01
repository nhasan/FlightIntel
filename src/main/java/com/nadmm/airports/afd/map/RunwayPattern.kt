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

/** A north-up line in marker dp. All strokes at a field use the same length scale. */
internal data class RunwayStroke(
    val direction: Offset, val center: Offset, val halfLength: Float, val width: Float,
) {
    fun clearance(point: Offset): Float {
        val delta = point - center
        return maxOf(abs(delta.dot(direction.right)) - width / 2, abs(delta.dot(direction)) - halfLength)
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
    // The catalog has no chart depiction flag. Expand short patterns that would merge in a disk.
    val diagram = longestHard >= 8070 || groups.size >= 3 || groups.any { it.size > 1 }
    val axes = groups.flatten()
    val lines = if (axes.size > 1 && axes.all { it.midpoint.isSpecified }) {
        positioned(axes, diagram)
    } else {
        schematic(groups, diagram)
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

private fun positioned(axes: List<Axis>, diagram: Boolean): List<RunwayStroke> {
    val ends = axes.flatMap { listOf(it.midpoint - it.half, it.midpoint + it.half) }
    val center = Offset(
        (ends.minOf { it.x } + ends.maxOf { it.x }) / 2,
        (ends.minOf { it.y } + ends.maxOf { it.y }) / 2,
    )
    val scale = (if (diagram) 9f else 5.9f) / ends.maxOf { (it - center).getDistance() }
    return axes.map { axis ->
        // Keep separate white centerlines where two closely spaced outlines meet.
        val gap = axes.filter { it !== axis && axis.parallel(it) }.minOfOrNull {
            abs((it.midpoint - axis.midpoint).dot(axis.direction.right)) * scale
        }
        val width = when {
            !diagram -> 1.65f
            gap == null -> 3.6f
            else -> (gap * 1.2f).coerceIn(1.55f, 3.6f)
        }
        RunwayStroke(axis.direction, (axis.midpoint - center) * scale, axis.feet * scale / 2, width)
    }
}

/** Older catalogs supply bearings but no coordinates. Separate parallel axes in runway ID order. */
private fun schematic(groups: List<List<Axis>>, diagram: Boolean): List<RunwayStroke> {
    val longest = groups.maxOf { group -> group.maxOf { it.feet } }
    val scale = (if (diagram) 8.5f else 5.8f) / longest
    return groups.flatMap { group ->
        val spacing = minOf(6f, 10f / (group.size - 1).coerceAtLeast(1))
        val width = if (diagram) minOf(4.2f, spacing * .8f) else 1.65f
        group.mapIndexed { index, runway ->
            val lane = (index - (group.size - 1) / 2f) * spacing
            val midpoint = if (lane == 0f) Offset.Zero else group.first().direction.right * lane
            RunwayStroke(runway.direction, midpoint, runway.feet * scale, width)
        }
    }
}
