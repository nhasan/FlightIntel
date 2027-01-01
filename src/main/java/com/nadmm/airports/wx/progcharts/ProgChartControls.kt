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

package com.nadmm.airports.wx.progcharts

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import com.nadmm.airports.wx.chart.ChartPeriods
import com.nadmm.airports.wx.chart.ChartStepper
import com.nadmm.airports.wx.chart.PeriodChip
import java.time.ZoneId

@Composable
internal fun ProgChartControls(
    chart: ProgChart, zone: ZoneId, select: (ProgChart) -> Unit, close: (() -> Unit)?,
) {
    val times = remember(chart.schedule, zone) { ProgChartTimes(chart.schedule, zone) }
    val selected = times.day(chart.index)
    val periods = times.periods(selected)
    Column {
        ChartPeriods(close) {
            PeriodChip("Analysis", selected == null) { select(chart.copy(index = 0)) }
            for (date in times.days) {
                PeriodChip(times.dateLabel(date), selected == date) {
                    if (selected != date) select(chart.copy(index = times.periods(date).first()))
                }
            }
        }
        if (periods.size > 1) {
            ChartPeriods(alignment = Alignment.CenterHorizontally) {
                for (index in periods) {
                    PeriodChip(times.timeLabel(index), chart.index == index) { select(chart.copy(index = index)) }
                }
            }
        }
        ChartStepper(chart.step(-1), chart.step(1), "Previous chart", "Next chart", select) { modifier ->
            Text(
                times.validLabel(chart.index), modifier,
                style = MaterialTheme.typography.titleSmall.copy(lineBreak = LineBreak.Heading),
                textAlign = TextAlign.Center,
            )
        }
    }
}
