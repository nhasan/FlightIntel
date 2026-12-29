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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.map.LegendSymbol
import com.nadmm.airports.ui.map.MapLegend

@Composable
internal fun TfrLegend(airport: String?, dismiss: () -> Unit) {
    MapLegend("TFR map legend", dismiss) {
        TfrStatusSymbols(includeExpired = false)
        if (airport != null) {
            val blue = colorResource(R.color.blue_800)
            val line = colorResource(R.color.dashed_line)
            LegendSymbol("Reference airport · $airport") { drawCircle(blue, 6.dp.toPx()) }
            LegendSymbol("$TFR_RADIUS_NM NM search radius") {
                val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))
                drawCircle(line, 10.dp.toPx(), style = Stroke(2.dp.toPx(), pathEffect = dash))
            }
        }
        Text("Small areas appear as dots. Tap an area or dot to see the restriction.")
        Text("Swipe left or right in the sheet or use the arrows to browse overlapping TFRs.")
    }
}

@Composable
internal fun TfrDetailLegend(dismiss: () -> Unit) {
    MapLegend("TFR area legend", dismiss) {
        TfrStatusSymbols(includeExpired = true)
        Text("A thicker outline marks a surface area inside another area.")
        Text("Areas with the same outline list their limits and times together. A line connects a moved label to its area.")
        Text("The selected area has darker shading and an underlined name.")
        Text("Tap a linked outline or label to read its area. Recenter fits all areas and clears the highlight.")
    }
}

@Composable
private fun TfrStatusSymbols(includeExpired: Boolean) {
    val context = LocalContext.current
    val statuses = listOf(TfrStatus.ACTIVE, TfrStatus.UPCOMING, TfrStatus.CHECK)
    for (status in if (includeExpired) statuses + TfrStatus.EXPIRED else statuses) {
        val color = Color(context.tfrAreaColor(status))
        LegendSymbol(status.label) {
            drawCircle(color.copy(alpha = 0.12f), 10.dp.toPx())
            drawCircle(color, 10.dp.toPx(), style = Stroke(2.dp.toPx()))
        }
    }
}
