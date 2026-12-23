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

package com.nadmm.airports.wx.sigmet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nadmm.airports.wx.chart.ExitFullScreenButton

@Composable
internal fun SigmetControls(category: SigmetCategory, select: (SigmetCategory) -> Unit, close: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth()) {
        if (close != null) ExitFullScreenButton(close)
        Layout(
            modifier = Modifier.weight(1f).selectableGroup(),
            content = {
                for (choice in SigmetCategory.entries) {
                    FilterChip(
                        selected = choice == category, onClick = { select(choice) },
                        label = { Text(choice.label) }, contentPadding = PaddingValues(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                    )
                }
            },
        ) { chips, constraints ->
            // Use the measured labels at the user's font size. Prefer a 3 + 2 split when space is tight.
            val gap = 4.dp.roundToPx()
            val width = constraints.maxWidth
            val sizes = chips.map { it.maxIntrinsicWidth(Constraints.Infinity).coerceAtLeast(48.dp.roundToPx()) }
            fun required(row: List<Int>) = row.sumOf { sizes[it] } + (row.size - 1) * gap
            val columns = listOf(chips.size, 3, 2).firstOrNull { count ->
                chips.indices.chunked(count).all { required(it) <= width }
            } ?: 1
            val rows = chips.indices.chunked(columns).map { row ->
                val spare = width - required(row)
                row.mapIndexed { i, index ->
                    val extra = (i + 1) * spare / row.size - i * spare / row.size
                    chips[index].measure(Constraints.fixedWidth(sizes[index] + extra))
                }
            }
            layout(width, rows.sumOf { row -> row.maxOf { it.height } }) {
                var y = 0
                for (row in rows) {
                    var x = 0
                    for (chip in row) {
                        chip.placeRelative(x, y)
                        x += chip.width + gap
                    }
                    y += row.maxOf { it.height }
                }
            }
        }
    }
}
