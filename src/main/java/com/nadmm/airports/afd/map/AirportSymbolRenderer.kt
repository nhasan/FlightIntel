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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.colorResource
import com.nadmm.airports.R
import com.nadmm.airports.ui.map.SYMBOL_HALO
import com.nadmm.airports.ui.map.SectionalInk
import com.nadmm.airports.ui.map.SectionalSymbols

@Composable
internal fun rememberAirportSymbols(): AirportSymbolRenderer {
    val towered = colorResource(R.color.airport_towered)
    val nonTowered = colorResource(R.color.airport_non_towered)
    return remember(towered, nonTowered) { AirportSymbolRenderer(towered, nonTowered) }
}

/** North-up airport symbols in dp about the origin, shared by the map and its legend. */
internal class AirportSymbolRenderer(
    private val towered: Color, private val nonTowered: Color,
) : SectionalSymbols<AirportMarker> {
    private val toweredText = SectionalInk.copy(alpha = .28f).compositeOver(towered)
    private val nonToweredText = SectionalInk.copy(alpha = .14f).compositeOver(nonTowered)

    override fun labelColor(marker: AirportMarker) = when (marker.airport.tower) {
        "Y" -> toweredText
        "N" -> nonToweredText
        else -> SectionalInk
    }

    override fun draw(scope: DrawScope, marker: AirportMarker) =
        draw(scope, marker.airport.tower, marker.heading, marker.heliport, marker.closed)

    fun draw(scope: DrawScope, tower: String, heading: Int?, heliport: Boolean, closed: Boolean) = with(scope) {
        val color = when (tower) {
            "Y" -> towered
            "N" -> nonTowered
            else -> Color.DarkGray
        }
        drawCircle(Color.White, SYMBOL_HALO, Offset.Zero)
        drawCircle(color, AIRPORT_RADIUS, Offset.Zero)
        when {
            closed -> {
                mark(-4f, -4f, 4f, 4f)
                mark(-4f, 4f, 4f, -4f)
            }
            heliport -> {
                mark(-3.4f, -4.5f, -3.4f, 4.5f)
                mark(3.4f, -4.5f, 3.4f, 4.5f)
                mark(-3.4f, 0f, 3.4f, 0f)
            }
            heading != null -> rotate(heading.toFloat(), Offset.Zero) {
                drawRoundRect(Color.White, Offset(-1.7f, -6.5f), Size(3.4f, 13f), CornerRadius(.6f))
            }
        }
    }

    private fun DrawScope.mark(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(Color.White, Offset(x1, y1), Offset(x2, y2), 2.2f, StrokeCap.Round)
}
