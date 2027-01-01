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
import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.afd.AirportRunway
import kotlin.math.sqrt

internal enum class AirportShape {
    HARD, DIAGRAM, OPEN, MILITARY, PRIVATE, HELIPORT, ULTRALIGHT, CLOSED, SEAPLANE, FOREIGN,
}

internal const val BEACON_SCALE = 1.25f
internal val beaconLowerTip = Offset(2.2f, 3.1f)
private val upperLeft = Offset(-9f, -9f)
private val upperRight = Offset(9f, -9f)

internal data class AirportSymbol(
    val shape: AirportShape,
    val runways: List<RunwayStroke> = emptyList(),
    val fuel: Boolean = false,
    val beacon: Boolean = false,
    val waterway: Boolean = false,
) {
    val largeDisk = shape == AirportShape.HARD && runways.size == 2
    val circleRadius = when {
        largeDisk -> 8.5f
        shape == AirportShape.HARD -> 7.6f
        else -> 6.8f
    }
    val topFuelTick = fuel && !beacon
    val beaconCenter = when {
        !beacon -> Offset.Zero
        shape != AirportShape.DIAGRAM -> {
            // Place the two lower tips on the circle at their actual horizontal offsets.
            val tip = beaconLowerTip * BEACON_SCALE
            Offset(0f, -sqrt(circleRadius * circleRadius - tip.x * tip.x) - tip.y)
        }
        clearance(upperLeft) > clearance(upperRight) -> upperLeft
        else -> upperRight
    }
    val symbolRadius = when {
        shape == AirportShape.DIAGRAM -> 14.5f
        largeDisk -> 13.5f
        else -> 12.5f
    }
    // Reserve extra space only above the center for the top point and its halo.
    val symbolAscent = maxOf(symbolRadius, -beaconCenter.y + 4.35f * BEACON_SCALE)

    private fun clearance(point: Offset) = runways.minOf { it.diagramClearance(point) }
}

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
    val pattern = runwayPattern(hard + other.filterNot { it.isGrass() }, longestHard)
    val shape = when {
        pattern.diagram -> AirportShape.DIAGRAM
        longestHard >= 1500 -> AirportShape.HARD
        airport.showMilitaryBadge || airport.showJointUseBadge -> AirportShape.MILITARY
        airport.use == "PR" -> AirportShape.PRIVATE
        else -> AirportShape.OPEN
    }
    return AirportSymbol(
        shape, pattern.lines,
        fuel = fuel && !pattern.diagram,
        beacon = airport.operational && airport.beaconSchedule == "SS-SR",
        waterway = water.isNotEmpty(),
    )
}

private fun AirportRunway.isHardSurface() = surface.split('-', '/').any {
    it == "ASPH" || it == "CONC" || it == "PEM"
}

private fun AirportRunway.isGrass() = surface.split('-', '/').any { it == "TURF" || it == "GRASS" }
