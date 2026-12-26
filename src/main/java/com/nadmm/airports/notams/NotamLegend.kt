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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R

@Composable
internal fun NotamLegend(dismiss: () -> Unit) {
    val notice = colorResource(R.color.red_700)
    val reference = colorResource(R.color.blue_800)
    val line = colorResource(R.color.dashed_line)
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("NOTAM map legend") },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Tap a red symbol, height label, line or shaded area to read the notice.")
                Symbol("Circle or area covered by the notice") {
                    drawCircle(notice.copy(alpha = 0.25f), 10.dp.toPx())
                    drawCircle(notice, 10.dp.toPx(), style = Stroke(2.dp.toPx()))
                }
                Symbol("Line or route") {
                    drawLine(notice, Offset(0f, size.height * .8f), Offset(size.width, size.height * .2f), 3.dp.toPx())
                }
                Symbol("Point in the notice") { drawCircle(notice, 6.dp.toPx()) }
                Symbol("Obstacle. Heights are in feet MSL with AGL in parentheses.") {
                    val foot = Offset(center.x, size.height * .85f)
                    for (side in listOf(-1, 1)) {
                        drawLine(notice, foot + Offset(side * 6.dp.toPx(), 0f), Offset(center.x, 2.dp.toPx()),
                            2.dp.toPx(), StrokeCap.Round)
                    }
                    drawCircle(notice, 3.dp.toPx(), foot)
                }
                Symbol("Airport or navaid reference point") { drawCircle(reference, 6.dp.toPx()) }
                Symbol("Distance in NM and magnetic direction from the reference point") {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))
                    drawLine(line, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx(), pathEffect = dash)
                }
            }
        },
    )
}

@Composable
private fun Symbol(description: String, draw: DrawScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Canvas(Modifier.size(26.dp), onDraw = draw)
        Text(description)
    }
}
