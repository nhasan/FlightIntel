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

package com.nadmm.airports.wx.gfa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nadmm.airports.wx.chart.ChartPicker
import com.nadmm.airports.wx.chart.ChartPickerButton
import com.nadmm.airports.wx.chart.ExitFullScreenButton

@Composable
internal fun GfaControls(
    forecast: GfaForecast, select: (GfaForecast) -> Unit, close: (() -> Unit)? = null,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val region = @Composable { modifier: Modifier ->
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            if (close != null) ExitFullScreenButton(close)
            ChartPickerButton(forecast.region.label, Modifier.weight(1f)) { choosing = true }
        }
    }
    val layers = @Composable { modifier: Modifier ->
        SingleChoiceSegmentedButtonRow(modifier) {
            GfaLayer.entries.forEachIndexed { index, layer ->
                SegmentedButton(
                    selected = layer == forecast.layer, onClick = { select(forecast.copy(layer = layer)) },
                    shape = SegmentedButtonDefaults.itemShape(index, GfaLayer.entries.size),
                    icon = {}, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                ) { Text(layer.label) }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val em = with(LocalDensity.current) { MaterialTheme.typography.labelLarge.fontSize.toDp() }
        val back = if (close == null) 0.dp else 48.dp
        val pairWidth = em * 16 + 84.dp + back
        val hoursWidth = maxOf(em * 2 + 18.dp, 48.dp) * 6 + 20.dp
        val gap = Arrangement.spacedBy(8.dp)
        val width = maxWidth
        if (width >= pairWidth + hoursWidth + 16.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
                region(Modifier.weight(1f))
                layers(Modifier.weight(1f))
                ForecastHours(forecast, select, Modifier.weight(2f))
            }
        } else {
            Column {
                if (width >= pairWidth) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
                        region(Modifier.weight(if (close == null) 1f else 1.25f))
                        layers(Modifier.weight(1.08f))
                    }
                } else {
                    region(Modifier.fillMaxWidth().padding(bottom = 4.dp))
                    layers(Modifier.fillMaxWidth())
                }
                ForecastHours(forecast, select, Modifier.fillMaxWidth(), split = width < hoursWidth)
            }
        }
    }
    if (choosing) {
        ChartPicker(
            "Forecast region", GfaRegion.entries, forecast.region, GfaRegion::label,
            dismiss = { choosing = false },
        ) {
            choosing = false
            select(forecast.copy(region = it))
        }
    }
}

@Composable
private fun ForecastHours(
    forecast: GfaForecast, select: (GfaForecast) -> Unit, modifier: Modifier, split: Boolean = false,
) {
    Column(modifier.selectableGroup()) {
        for (row in GfaForecast.hours.chunked(if (split) 3 else 6)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (hour in row) {
                    FilterChip(
                        selected = hour == forecast.hour, onClick = { select(forecast.copy(hour = hour)) },
                        label = { Text("${hour}h") },
                        modifier = Modifier.weight(1f).semantics { contentDescription = "$hour hour forecast" },
                        contentPadding = PaddingValues(horizontal = 2.dp), horizontalArrangement = Arrangement.Center,
                    )
                }
            }
        }
    }
}
