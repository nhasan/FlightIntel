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

package com.nadmm.airports.dof

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.map.LegendSymbol
import com.nadmm.airports.ui.map.MapLegend

@Composable
internal fun ObstacleLegend(reference: String, dismiss: () -> Unit) {
    MapLegend("Obstacle map legend", dismiss) {
        val density = LocalDensity.current.density
        val symbols = remember(density) { ObstacleSymbols(density) }
        LegendSymbol(reference.replaceFirstChar { it.uppercase() }) {
            drawCircle(Color(ObstacleSymbols.POSITION_COLOR), 6.dp.toPx())
        }
        symbols.Example("Below 1,000 ft AGL")
        symbols.Example("1,000 ft AGL or higher", tall = true)
        symbols.Example("Lighted obstacle", lighted = true)
        symbols.Example("Group of obstacles", group = true)
        symbols.Example("At least 100 ft AGL within 1 NM of $reference", near = true)
        symbols.Example("Selected obstacle", selected = true)
        Text("Labels show feet MSL with AGL in parentheses. The tallest obstacle has a larger label.")
        Text("The ten tallest over 100 ft AGL and all red obstacles get labels.")
        Text("Tap a symbol or height for details. Zoom in to separate nearby obstacles.")
    }
}

@Composable
private fun ObstacleSymbols.Example(
    description: String, tall: Boolean = false, lighted: Boolean = false, group: Boolean = false,
    near: Boolean = false, selected: Boolean = false,
) {
    LegendSymbol(description) {
        val y = center.y + (height(tall) + rays(lighted)) / 2
        drawIntoCanvas { draw(it.nativeCanvas, center.x, y, tall, lighted, group, near, selected) }
    }
}
