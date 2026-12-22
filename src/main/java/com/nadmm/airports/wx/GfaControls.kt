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

package com.nadmm.airports.wx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R

@Composable
internal fun GfaControls(
    forecast: GfaForecast, select: (GfaForecast) -> Unit, close: (() -> Unit)? = null,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val region = @Composable { modifier: Modifier ->
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            if (close != null) {
                IconButton(onClick = close) {
                    Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Exit full screen")
                }
            }
            OutlinedButton(
                onClick = { choosing = true },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            ) {
                Text(forecast.region.label, textAlign = TextAlign.Center)
                Icon(painterResource(R.drawable.ic_outline_arrow_drop_down_24), null)
            }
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
    if (choosing) RegionPicker(forecast.region, dismiss = { choosing = false }) {
        choosing = false
        select(forecast.copy(region = it))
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegionPicker(current: GfaRegion, dismiss: () -> Unit, select: (GfaRegion) -> Unit) {
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            val em = with(LocalDensity.current) { MaterialTheme.typography.labelLarge.fontSize.toDp() }
            val columns = if (maxWidth >= em * 16 + 48.dp) 3 else 1
            val gap = Arrangement.spacedBy(8.dp)
            Column(
                Modifier.fillMaxWidth().selectableGroup().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                verticalArrangement = gap,
            ) {
                Text(
                    "Forecast region", Modifier.padding(bottom = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                RegionOption(GfaRegion.US, current, select, Modifier.fillMaxWidth())
                for (regions in GfaRegion.entries.drop(1).chunked(columns)) {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = gap) {
                        for (region in regions) {
                            RegionOption(region, current, select, Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RegionOption(region: GfaRegion, current: GfaRegion, select: (GfaRegion) -> Unit, modifier: Modifier) {
    val selected = region == current
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected, onClick = { select(region) }, modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerHighest,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
    ) {
        Box(Modifier.heightIn(min = 56.dp).padding(6.dp), contentAlignment = Alignment.Center) {
            Text(region.label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}
