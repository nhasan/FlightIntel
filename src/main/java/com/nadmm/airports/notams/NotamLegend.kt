/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.map.LegendSymbol
import com.nadmm.airports.ui.map.MapLegend

@Composable
internal fun NotamLegend(symbols: NotamSymbolRenderer, dismiss: () -> Unit) {
    MapLegend("NOTAM map legend", dismiss) {
        Text("Tap a red symbol, height label, line or shaded area to read the notice.")
        LegendSymbol("Circle or area covered by the notice") {
            drawCircle(symbols.areaFill, 10.dp.toPx())
            drawCircle(symbols.notice, 10.dp.toPx(), style = symbols.areaOutline)
        }
        LegendSymbol("Line or route") {
            drawLine(symbols.notice, Offset(0f, size.height * .8f), Offset(size.width, size.height * .2f), symbols.routeWidth)
        }
        LegendSymbol("Point in the notice") { symbols.drawPoint(this, center, symbols.notice) }
        LegendSymbol("Obstacle. Heights are in feet MSL with AGL in parentheses.") {
            symbols.drawObstacleExample(this)
        }
        LegendSymbol("Airport or navaid reference point") {
            symbols.drawPoint(this, center, symbols.reference)
        }
        LegendSymbol("Distance in NM and magnetic direction from the reference point") {
            symbols.drawConnector(this, Offset(0f, center.y), Offset(size.width, center.y))
        }
    }
}
