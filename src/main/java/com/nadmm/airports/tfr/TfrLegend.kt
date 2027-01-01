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

package com.nadmm.airports.tfr

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.map.LegendSymbol
import com.nadmm.airports.ui.map.MapLegend
import com.nadmm.airports.ui.map.SearchRadiusLegend

private val currentStatuses = listOf(TfrStatus.ACTIVE, TfrStatus.UPCOMING, TfrStatus.CHECK)

@Composable
internal fun TfrLegend(airport: String?, symbols: TfrOverviewRenderer, dismiss: () -> Unit) {
    MapLegend("TFR map legend", dismiss) {
        for (status in currentStatuses) {
            LegendSymbol(status.label) { symbols.drawExample(this, status) }
        }
        LegendSymbol("Small area") { symbols.drawDot(this, center, TfrStatus.UPCOMING) }
        LegendSymbol("Selected area") { symbols.drawExample(this, TfrStatus.ACTIVE, focused = true) }
        if (airport != null) {
            LegendSymbol("Reference airport · $airport") { symbols.drawAirportPoint(this, center) }
            SearchRadiusLegend("$TFR_RADIUS_NM NM search radius", symbols.radius)
        }
        Text("Tap an area or dot to see the restriction.")
        Text("Swipe left or right in the sheet or use the arrows to browse overlapping TFRs.")
    }
}

@Composable
internal fun TfrDetailLegend(symbols: TfrDetailRenderer, dismiss: () -> Unit) {
    MapLegend("TFR area legend", dismiss) {
        for (status in currentStatuses + TfrStatus.EXPIRED) {
            val style = TfrDetailStyle(status)
            LegendSymbol(status.label) { symbols.drawExample(this, style) }
        }
        val inner = TfrDetailStyle(TfrStatus.ACTIVE, surface = true)
        LegendSymbol("Inner surface area") { symbols.drawExample(this, inner) }
        val selected = TfrDetailStyle(TfrStatus.ACTIVE, selected = true)
        LegendSymbol("Selected area") { symbols.drawExample(this, selected) }
        LegendSymbol("Line to a moved label") {
            val distance = 8.dp.toPx()
            val delta = Offset(distance, -distance)
            symbols.drawLeader(this, center - delta, center + delta, TfrStatus.UPCOMING)
        }
        Text("A thicker outline marks a surface area inside another area.")
        Text("Areas with the same outline list their limits and times together. A line connects a moved label to its area.")
        Text("The selected area has darker shading and an underlined name.")
        Text("Tap a linked outline or label to read its area. Recenter fits all areas and clears the highlight.")
    }
}
