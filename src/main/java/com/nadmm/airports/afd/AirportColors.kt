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

package com.nadmm.airports.afd

import androidx.compose.ui.graphics.Color

/** The caller supplies the neutral color for a missing or unrecognized tower code. */
internal class AirportColors(val towered: Color, val nonTowered: Color) {
    fun forTower(tower: String, unknown: Color) = when (tower) {
        "Y" -> towered
        "N" -> nonTowered
        else -> unknown
    }
}

internal val AirportBaseColors = AirportColors(
    towered = Color(0xFF4080C0),
    nonTowered = Color(0xFFA0305C),
)

internal fun jointUseContainer(dark: Boolean) = if (dark) Color(0xFF714B00) else Color(0xFFFFC107)
