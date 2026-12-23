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

package com.nadmm.airports.wx.windsaloft

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.wx.utils.WindBarb

@Composable
internal fun WindValue(reading: WindsReading, modifier: Modifier = Modifier, directionOnly: Boolean = false) {
    Row(
        modifier, horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        reading.barb?.let { Barb(it) }
        Text(if (directionOnly) reading.direction else reading.wind, textAlign = TextAlign.End)
    }
}

/** Draw in true degrees, with room for multiple 50 kt pennants along the same staff. */
@Composable
private fun Barb(barb: WindBarb) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(24.dp)) {
        rotate(barb.degrees.toFloat()) {
            val unit = size.minDimension
            val x = center.x
            val stroke = unit * .062f
            val top = unit * .14f
            val length = unit * .28f
            val count = barb.fullBarbs + if (barb.halfBarb) 1 else 0
            val step = unit * .60f / maxOf(5f, barb.pennants * 1.5f + count)
            // A nonsensical speed in a damaged file must not cause an unbounded drawing loop.
            if (step < stroke) return@rotate
            val origin = Offset(x, unit * .88f)
            drawCircle(tint, unit * .075f, origin, style = Stroke(stroke))
            var y = if (barb.pennants == 0) top + step else top
            drawLine(tint, Offset(x, y), Offset(x, origin.y - unit * .075f), stroke)
            repeat(barb.pennants) {
                drawPath(Path().apply {
                    moveTo(x, y)
                    lineTo(x + length, y)
                    lineTo(x, y + step * 1.25f)
                    close()
                }, tint)
                y += step * 1.5f
            }
            if (barb.pennants > 0 && count > 0) y += step * .5f
            if (barb.fullBarbs == 0 && barb.pennants == 0) y += step
            repeat(count) { index ->
                val fraction = if (index == barb.fullBarbs) .5f else 1f
                drawLine(tint, Offset(x, y), Offset(x + length * fraction, y - step * fraction), stroke)
                y += step
            }
        }
    }
}
