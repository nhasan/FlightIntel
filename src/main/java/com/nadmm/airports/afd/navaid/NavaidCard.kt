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

package com.nadmm.airports.afd.navaid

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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nadmm.airports.afd.navaid.map.NavaidIcon
import com.nadmm.airports.afd.navaid.map.NavaidSymbol
import com.nadmm.airports.ui.facilityCardColors

@Composable
internal fun NavaidCard(navaid: Navaid, wide: Boolean, popup: Boolean = false, open: () -> Unit) {
    Card(onClick = open, modifier = Modifier.fillMaxWidth(), colors = facilityCardColors(popup)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NavaidIcon(NavaidSymbol.forType(navaid.type))
            val title = listOf(navaid.name, navaid.type).filter(String::isNotBlank).joinToString(" · ")
            val tuning = navaid.frequency ?: navaid.channelLabel
            val channel = navaid.channelLabel.takeIf { navaid.frequency != null }
            Column(Modifier.weight(1f)) {
                FlowRow(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Identifier(navaid)
                    if (!wide && tuning != null) Frequency(tuning)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Fact(title, Modifier.weight(1f))
                    if (!wide && channel != null) Fact(channel)
                }
                if (!wide) Position(navaid)
            }
            if (wide) Column(Modifier.weight(1.2f)) {
                if (tuning != null) {
                    Row(
                        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Frequency(tuning)
                        if (channel != null) Fact(channel)
                    }
                }
                Position(navaid)
            }
        }
    }
}

@Composable
private fun Identifier(navaid: Navaid) {
    FlowRow(
        Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(navaid.ident, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Morse(navaid)
    }
}

@Composable
internal fun Morse(navaid: Navaid) {
    navaid.morse?.let {
        Text(
            it, Modifier.clearAndSetSemantics { contentDescription = "Morse code for ${navaid.ident}" },
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Frequency(value: String) {
    Text(value, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Position(navaid: Navaid) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Fact(navaid.location, Modifier.padding(end = 8.dp))
        navaid.radialLabel?.let { radial ->
            Fact(radial, Modifier.semantics { contentDescription = "${navaid.ident} radial ${navaid.radial}" })
        }
    }
}

@Composable
private fun Fact(value: String, modifier: Modifier = Modifier) {
    Text(value, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
