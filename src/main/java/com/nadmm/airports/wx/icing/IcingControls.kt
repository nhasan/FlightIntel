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

package com.nadmm.airports.wx.icing

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.nadmm.airports.wx.chart.ChartPeriods
import com.nadmm.airports.wx.chart.ChartPicker
import com.nadmm.airports.wx.chart.ChartPickerButton
import com.nadmm.airports.wx.chart.ChartStepper
import com.nadmm.airports.wx.chart.PeriodChip

@Composable
internal fun IcingControls(forecast: IcingForecast, select: (IcingForecast) -> Unit, close: (() -> Unit)?) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Column {
        ChartPeriods(close) {
            for (hour in IcingForecast.hours) {
                val label = if (hour == 0) "Analysis" else "${hour}h"
                PeriodChip(
                    label, forecast.hour == hour,
                    Modifier.semantics { contentDescription = IcingForecast.periodLabel(hour) },
                ) { select(forecast.copy(hour = hour)) }
            }
        }
        ChartStepper(forecast.step(-1), forecast.step(1), "Previous altitude", "Next altitude", select) { modifier ->
            ChartPickerButton(forecast.altitude.label, modifier) { choosing = true }
        }
    }
    if (choosing) {
        ChartPicker(
            "Icing altitude", IcingAltitude.entries, forecast.altitude, IcingAltitude::label,
            dismiss = { choosing = false },
        ) {
            choosing = false
            select(forecast.copy(altitude = it))
        }
    }
}
