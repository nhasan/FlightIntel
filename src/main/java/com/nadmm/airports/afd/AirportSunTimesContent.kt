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

package com.nadmm.airports.afd

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneOffset

@Composable
internal fun rememberSunDisplay(data: AirportDetailsData, now: Long, localTime: Boolean): AirportSunDisplay? {
    val airport = data.overview.airport
    val instant = Instant.ofEpochMilli(now)
    val date = instant.atZone(data.zone ?: ZoneOffset.UTC).toLocalDate()
    val times = remember(airport.latitude, airport.longitude, data.zone, date) {
        airportSunTimes(airport.latitude, airport.longitude, data.zone, date)
    }
    return remember(times, instant, localTime) { times?.let { AirportSunDisplay(it, instant, localTime) } }
}

@Composable
internal fun AirportSunTimesContent(display: AirportSunDisplay, wide: Boolean) {
    if (wide) {
        DividedColumns {
            Row(Modifier.fillMaxWidth()) {
                SunTable(display, Modifier.weight(1f))
                NightFlying(display, Modifier.weight(1f))
            }
        }
    } else {
        SunTable(display, Modifier.fillMaxWidth())
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        NightFlying(display, Modifier.fillMaxWidth())
    }
}

@Composable
private fun SunTable(display: AirportSunDisplay, modifier: Modifier) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val type = MaterialTheme.typography
    BoxWithConstraints(modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val clockWidth = 76.dp * scale
        val stacked = maxWidth < 112.dp * scale + clockWidth * display.columns.size
        Column(Modifier.fillMaxWidth()) {
            Text(display.date, Modifier.semantics { heading() }, style = type.titleSmall)
            Text(display.zone, Modifier.padding(top = 2.dp, bottom = 6.dp), color = secondary, style = type.bodyMedium)
            if (!stacked) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    for (column in display.columns) {
                        Text(
                            column.title, Modifier.width(clockWidth), color = secondary,
                            textAlign = TextAlign.End, style = type.labelMedium,
                        )
                    }
                }
            }
            val rows = listOf(display.current) + display.events
            for (row in rows) {
                val description = row.times.mapIndexed { i, value ->
                    display.columns[i].title + " " + value.replace("⁻¹", " previous day").replace("⁺¹", " following day")
                }.joinToString()
                val color = if (row.prominent) MaterialTheme.colorScheme.onSurface else secondary
                val style = if (row.prominent) type.bodyLarge.copy(fontWeight = FontWeight.Medium) else type.bodyMedium
                FlowRow(
                    Modifier.fillMaxWidth().padding(vertical = 5.dp).clearAndSetSemantics {
                        contentDescription = "${row.label}, $description"
                    },
                    horizontalArrangement = if (stacked) Arrangement.spacedBy(16.dp) else Arrangement.Start,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(row.label, if (stacked) Modifier.fillMaxWidth() else Modifier.weight(1f), color = color, style = style)
                    for ([index, value] in row.times.withIndex()) {
                        Text(
                            if (stacked) "${display.columns[index].title}\u00a0$value" else value,
                            if (stacked) Modifier else Modifier.width(clockWidth),
                            style = style.copy(fontFeatureSettings = "tnum"), color = color, textAlign = TextAlign.End,
                        )
                    }
                }
                if (row == display.current && display.events.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 3.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            for (note in display.notes) {
                Text(note, Modifier.padding(top = 4.dp), style = type.bodyMedium, color = secondary)
            }
        }
    }
}

@Composable
private fun NightFlying(display: AirportSunDisplay, modifier: Modifier) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val type = MaterialTheme.typography
    Column(modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Night flying", Modifier.semantics { heading() }, style = type.titleSmall)
        for (info in listOf(display.logging, display.passenger)) {
            BoxWithConstraints(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                val stacked = maxWidth < 280.dp * LocalDensity.current.fontScale
                FlowRow(
                    Modifier.fillMaxWidth(), maxItemsInEachRow = if (stacked) 1 else 2,
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Column(if (stacked) Modifier else Modifier.weight(1f)) {
                        Text(info.title, style = type.bodyMedium)
                        Text(info.rule, style = type.bodySmall, color = secondary)
                    }
                    Column(
                        if (stacked) Modifier else Modifier.weight(1f),
                        horizontalAlignment = if (stacked) Alignment.Start else Alignment.End,
                    ) {
                        Text(info.status, style = type.titleSmall)
                        if (info.change != null) {
                            Text(
                                info.change, style = type.bodySmall, color = secondary,
                                textAlign = if (stacked) TextAlign.Start else TextAlign.End,
                            )
                        }
                    }
                }
            }
        }
        Text("Calculated times. Verify with the Air Almanac.", color = secondary, style = type.bodySmall)
    }
}
