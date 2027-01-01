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
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.FavoriteButton
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.utils.DataUtils

@Composable
internal fun AirportCard(
    airport: AirportListDataModel,
    wide: Boolean,
    favorite: Boolean,
    open: () -> Unit,
    setFavorite: (Boolean) -> Unit,
) {
    Card(
        onClick = open, modifier = Modifier.fillMaxWidth(),
        colors = facilityCardColors(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (wide) {
                    AirportHeading(airport, Modifier.weight(2f).padding(vertical = 8.dp))
                    AirportFacts(airport, Modifier.weight(3f).padding(start = 12.dp, top = 8.dp, bottom = 8.dp))
                } else {
                    // Keep the city against the next line even when the heart is taller than the text.
                    AirportHeading(airport, Modifier.weight(1f).align(Alignment.Bottom).padding(top = 8.dp))
                }
                FavoriteButton(airport.code, favorite, setFavorite)
            }
            if (!wide) AirportFacts(airport, Modifier.padding(end = 8.dp, bottom = 8.dp))
        }
    }
}

@Composable
private fun AirportHeading(airport: AirportListDataModel, modifier: Modifier) {
    val type = MaterialTheme.typography
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AirportIdentifier(airport, Modifier.alignByBaseline())
            Text(airport.name, Modifier.alignByBaseline(), style = type.titleMedium)
        }
        val subtitle = airport.subtitle
        if (airport.hasUseBadge) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (subtitle.isNotEmpty()) AirportFact(subtitle)
                AirportUseBadges(airport)
            }
        } else {
            AirportFact(subtitle)
        }
    }
}

@Composable
internal fun AirportIdentifier(
    airport: AirportListDataModel,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
) {
    Text(
        airport.code,
        modifier.semantics {
            stateDescription = when (airport.tower) {
                "Y" -> "Towered"
                "N" -> "Non-towered"
                else -> "Tower status unknown"
            }
        },
        color = AirportBaseColors.forTower(airport.tower, MaterialTheme.colorScheme.onSurface),
        style = style, fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun AirportFacts(airport: AirportListDataModel, modifier: Modifier) {
    Column(modifier) {
        airport.position?.let { position ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AirportFact(position, Modifier.weight(1f))
                airport.elevationLabel?.let { AirportFact(it) }
            }
        }
        if (!airport.operational) {
            Text(DataUtils.decodeStatus(airport.status), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.error)
            return@Column
        }
        if (airport.frequencies.isNotEmpty()) FrequencyFacts(airport.frequencies)
        val landingArea = airport.landingAreaLabel
        val rightTraffic = airport.rightTrafficLabel
        if (landingArea != null || rightTraffic != null || airport.fuels.isNotEmpty()) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (landingArea != null) AirportFact(landingArea, Modifier.padding(end = 8.dp))
                if (rightTraffic != null) {
                    // Keep RP beside the runway even when fuel wraps to the next line.
                    AirportFact(rightTraffic.replace(' ', '\u00a0'), Modifier.weight(1f).padding(end = 8.dp))
                }
                if (airport.fuels.isNotEmpty()) AirportFact(airport.fuels.joinToString(" · "))
            }
        }
    }
}

@Composable
private fun FrequencyFacts(frequencies: List<String>) {
    val gap = 16.dp
    @Composable
    fun Labels(labels: List<String>) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (label in labels) AirportFact(label)
        }
    }
    if (frequencies.none { it.startsWith("TWR ") || it.startsWith("GND ") }) {
        Labels(frequencies)
        return
    }
    BoxWithConstraints {
        val width = constraints.maxWidth
        val spacing = with(LocalDensity.current) { gap.roundToPx() }
        val text = rememberTextMeasurer()
        val style = airportFactStyle
        val labels = remember(frequencies, width, spacing, text, style) {
            fitFrequencyLabels(frequencies, width, spacing) { text.measure(it, style).size.width }
        }
        Labels(labels)
    }
}

/** Prefer full service names without adding a line to the card or breaking a frequency pair. */
internal fun fitFrequencyLabels(
    labels: List<String>, width: Int, spacing: Int, measure: (String) -> Int,
): List<String> {
    val widths = IntArray(labels.size) { measure(labels[it]) }
    fun lines(): Int {
        var count = 1
        var used = 0
        for (size in widths) {
            if (used > 0 && used + spacing + size > width) {
                count++
                used = 0
            }
            used += if (used == 0) size else spacing + size
        }
        return count
    }
    val limit = lines()
    return labels.mapIndexed { index, label ->
        val service = label.substringBefore(' ')
        val title = frequencyTitle(service)
        if (title == service) return@mapIndexed label
        val full = title + label.substring(service.length)
        val compactWidth = widths[index]
        widths[index] = measure(full)
        if (widths[index] <= width && lines() <= limit) full else {
            widths[index] = compactWidth
            label
        }
    }
}

private val airportFactStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading)

@Composable
private fun AirportFact(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = airportFactStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
