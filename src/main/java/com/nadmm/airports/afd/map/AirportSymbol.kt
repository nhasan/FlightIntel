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

import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.afd.AirportRunway
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal enum class AirportShape {
    HARD, DIAGRAM, OPEN, MILITARY, PRIVATE, HELIPORT, ULTRALIGHT, CLOSED, SEAPLANE, FOREIGN,
}

internal data class AirportSymbol(
    val shape: AirportShape,
    val runways: List<RunwayStroke> = emptyList(),
    val fuel: Boolean = false,
    val beacon: Boolean = false,
    val waterway: Boolean = false,
) {
    // Put the beacon in the upper corner with more room beside an outlined pattern.
    val beaconX = if (beacon && shape == AirportShape.DIAGRAM &&
        clearance(-BEACON_OFFSET) > clearance(BEACON_OFFSET)
    ) -BEACON_OFFSET else BEACON_OFFSET

    private fun clearance(x: Float) = runways.minOf { line ->
        val angle = Math.toRadians(line.heading.toDouble())
        val across = x * cos(angle) - BEACON_OFFSET * sin(angle) - line.offset
        val along = x * sin(angle) + BEACON_OFFSET * cos(angle)
        maxOf(abs(across) - line.width / 2, abs(along) - line.halfLength)
    }
}

internal const val BEACON_OFFSET = 8.1f

/** North-up geometry in dp. The offset separates parallel runways across their common axis. */
internal data class RunwayStroke(
    val heading: Int, val offset: Float, val halfLength: Float, val width: Float,
)

// FAA Aeronautical Chart User's Guide, VFR symbols, pp. 14 and 23–24.
internal fun airportSymbol(airport: AirportListDataModel): AirportSymbol {
    if (airport.status == "CI" || airport.status == "CP") return AirportSymbol(AirportShape.CLOSED)
    if (airport.foreignMapSymbol) return AirportSymbol(AirportShape.FOREIGN)
    val fuel = airport.fuels.isNotEmpty() && airport.use == "PU"
    when (airport.siteNumber.lastOrNull()) {
        'H' -> return AirportSymbol(AirportShape.HELIPORT)
        'U' -> return AirportSymbol(AirportShape.ULTRALIGHT)
        'C' -> return AirportSymbol(AirportShape.SEAPLANE, fuel = fuel)
    }

    val [water, land] = airport.mapRunways.partition { it.surface.startsWith("WATER") }
    if (water.isNotEmpty() && land.isEmpty()) return AirportSymbol(AirportShape.SEAPLANE, fuel = fuel)
    val [hard, other] = land.partition { it.isHardSurface() }
    val longestHard = hard.maxOfOrNull { it.lengthFeet } ?: 0
    // Drop separate grass strips before choosing a diagram or scaling the remaining runways.
    val groups = if (longestHard >= 1500) {
        parallelGroups(hard + other.filterNot { it.isGrass() })
    } else emptyList()
    // The catalog has no chart depiction flag. Expand short patterns that would merge in a disk.
    val diagram = groups.isNotEmpty() &&
        (longestHard >= 8070 || groups.size >= 3 || groups.any { it.size > 1 })
    val shape = when {
        diagram -> AirportShape.DIAGRAM
        longestHard >= 1500 -> AirportShape.HARD
        airport.showMilitaryBadge || airport.showJointUseBadge -> AirportShape.MILITARY
        airport.use == "PR" -> AirportShape.PRIVATE
        else -> AirportShape.OPEN
    }
    return AirportSymbol(
        shape, runwayStrokes(groups, diagram),
        fuel = fuel && !diagram,
        beacon = airport.operational && airport.beaconSchedule == "SS-SR",
        waterway = water.isNotEmpty(),
    )
}

private fun AirportRunway.isHardSurface() = surface.split('-', '/').any {
    it == "ASPH" || it == "CONC" || it == "PEM"
}

private fun AirportRunway.isGrass() = surface.split('-', '/').any { it == "TURF" || it == "GRASS" }

private data class RunwayAxis(val heading: Int, val lengthFeet: Int)

private fun parallelGroups(land: List<AirportRunway>): List<List<RunwayAxis>> {
    val groups = mutableListOf<MutableList<RunwayAxis>>()
    // Use the designator only to order lanes. It gives no true heading.
    val byLane = compareBy<AirportRunway>({ it.id.take(2) }, { "LCR".indexOf(it.id.getOrNull(2) ?: ' ') }, { it.id })
    for (runway in land.sortedWith(byLane)) {
        val heading = runway.trueHeading?.takeIf { it in 1..360 } ?: continue
        val axis = RunwayAxis(heading, runway.lengthFeet)
        val group = groups.firstOrNull {
            val angle = abs(it.first().heading - heading) % 180
            minOf(angle, 180 - angle) <= 3
        }
        if (group == null) groups.add(mutableListOf(axis)) else group.add(axis)
    }
    return groups
}

private fun runwayStrokes(groups: List<List<RunwayAxis>>, diagram: Boolean): List<RunwayStroke> {
    val longest = groups.maxOfOrNull { group -> group.maxOf { it.lengthFeet } } ?: return emptyList()
    return groups.flatMap { group ->
        // Limit the outer lane to 5 dp so the rotated runway and white border fit the layer.
        val spacing = minOf(6f, 10f / (group.size - 1).coerceAtLeast(1))
        val width = if (diagram) minOf(4.2f, spacing * .8f) else 1.65f
        group.mapIndexed { index, runway ->
            val reversed = abs(runway.heading - group.first().heading) in 91..269
            val lane = (index - (group.size - 1) / 2f) * if (reversed) -spacing else spacing
            val ratio = (runway.lengthFeet.toFloat() / longest).coerceAtLeast(.55f)
            RunwayStroke(runway.heading, lane, (if (diagram) 8.5f else 5.8f) * ratio, width)
        }
    }
}
