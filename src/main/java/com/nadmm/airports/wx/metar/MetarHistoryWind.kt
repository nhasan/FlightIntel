/*
 * FlightIntel for Pilots
 *
 * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.wx.metar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import com.nadmm.airports.wx.StationDetails
import com.nadmm.airports.wx.utils.WindBarb
import com.nadmm.airports.wx.utils.rememberWindBarbRenderer
import kotlin.math.abs

internal class HistoryWindSymbol(val reading: String, val barb: WindBarb?, val label: String?)

internal class HistoryWindTrack(
    observations: List<Metar>, details: StationDetails?, val positions: List<Float>,
) {
    val symbols = observations.map { metar ->
        val wind = metar.windReading(details) ?: return@map null
        val label = when {
            wind.barb != null || metar.windSpeedKnots == 0 -> null
            metar.windDirDegrees == 0 || metar.rawText?.contains(" VRB") == true -> "VRB"
            else -> "?"
        }
        HistoryWindSymbol(wind.value, wind.barb, label)
    }

    // The list retains every report. Keep the selected symbol and fit the others at their actual times.
    fun visible(selected: Int, separation: Float): List<Int> = buildList {
        for (i in positions.indices.reversed()) {
            if (symbols[i] == null) continue
            if (i != selected && symbols[selected] != null && abs(positions[i] - positions[selected]) < separation) continue
            if (isEmpty() || positions[last()] - positions[i] >= separation) add(i)
        }
    }

    fun hit(selected: Int, separation: Float, fraction: Float): Int? =
        visible(selected, separation).minByOrNull { abs(positions[it] - fraction) }
            ?.takeIf { abs(positions[it] - fraction) <= separation / 2 }
}

@Composable
internal fun HistoryWindBarbs(
    wind: HistoryWindTrack, selected: Int, left: Float, right: Float,
    labels: Map<String, TextLayoutResult>, colors: List<Color>, onSelect: (Int) -> Unit,
) {
    val renderer = rememberWindBarbRenderer()
    val guide = MaterialTheme.colorScheme.primary
    Canvas(
        Modifier.fillMaxWidth().height(48.dp).pointerInput(wind, selected, left, right, onSelect) {
            detectTapGestures { tap ->
                val width = size.width - left - right
                if (width > 0f) wind.hit(selected, 2 * right / width, (tap.x - left) / width)?.let(onSelect)
            }
        },
    ) {
        val width = size.width - left - right
        if (width <= 0f) return@Canvas
        val radius = minOf(right - 2.dp.toPx(), center.y - 2.dp.toPx())
        fun x(index: Int) = left + width * wind.positions[index]
        val selectedX = x(selected)
        if (wind.symbols[selected] == null) {
            drawLine(guide, Offset(selectedX, 0f), Offset(selectedX, size.height), 1.dp.toPx())
        } else {
            drawLine(guide, Offset(selectedX, 0f), Offset(selectedX, center.y - radius), 1.dp.toPx())
            drawLine(guide, Offset(selectedX, center.y + radius), Offset(selectedX, size.height), 1.dp.toPx())
            drawCircle(guide, radius, Offset(selectedX, center.y), style = Stroke(1.5.dp.toPx()))
        }
        for (i in wind.visible(selected, 2 * right / width)) {
            val symbol = checkNotNull(wind.symbols[i])
            val point = Offset(x(i), center.y)
            val color = colors[i]
            when {
                symbol.barb != null -> renderer.drawIcon(this, symbol.barb, color, point)
                symbol.label != null -> {
                    val text = labels.getValue(symbol.label)
                    drawText(text, color, point - Offset(text.size.width / 2f, text.size.height / 2f))
                }
                else -> drawCircle(color, 5.dp.toPx(), point, style = Stroke(1.5.dp.toPx()))
            }
        }
    }
}
