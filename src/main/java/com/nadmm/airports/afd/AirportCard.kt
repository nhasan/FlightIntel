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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.FavoriteButton
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.utils.DataUtils

@Composable
internal fun AirportCard(
    airport: AirportListDataModel,
    wide: Boolean,
    favorite: Boolean,
    open: () -> Unit,
    popup: Boolean = false,
    setFavorite: (Boolean) -> Unit,
) {
    Card(
        onClick = open, modifier = Modifier.fillMaxWidth(),
        colors = facilityCardColors(popup),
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
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AirportIdentifier(airport, Modifier.alignByBaseline())
            Text(airport.name, Modifier.alignByBaseline(), style = type.titleMedium)
        }
        Text(
            airport.subtitle,
            color = colors.onSurfaceVariant,
            style = type.bodyMedium.copy(lineBreak = LineBreak.Heading),
        )
    }
}

@Composable
internal fun AirportIdentifier(
    airport: AirportListDataModel,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
) {
    val color = when (airport.tower) {
        "Y" -> colorResource(R.color.airport_towered)
        "N" -> colorResource(R.color.airport_non_towered)
        else -> MaterialTheme.colorScheme.onSurface
    }
    Text(
        airport.code,
        modifier.semantics {
            stateDescription = when (airport.tower) {
                "Y" -> "Towered"
                "N" -> "Non-towered"
                else -> "Tower status unknown"
            }
        },
        color = color, style = style, fontWeight = FontWeight.Bold,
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
        if (airport.frequencies.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (frequency in airport.frequencies) AirportFact(frequency)
            }
        }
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
private fun AirportFact(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier,
        style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
