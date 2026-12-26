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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.ExpandableSection

@Composable
internal fun FssOutletsSection(
    outlets: List<FssOutlet>?, radius: Int, expanded: Boolean, toggle: () -> Unit, open: (AirportDestination) -> Unit,
) {
    ExpandableSection(
        "FSS outlets", expanded, toggle.takeUnless { outlets.isNullOrEmpty() },
        summary = fssSummary(outlets?.size, radius), compact = true,
    ) {
        outlets.orEmpty().forEachIndexed { index, outlet ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FssOutletRow(outlet, open)
        }
    }
}

@Composable
private fun FssOutletRow(outlet: FssOutlet, open: (AirportDestination) -> Unit) {
    val station = outlet.navaid
    val action = if (station == null) Modifier else Modifier.clickable(
        role = Role.Button, onClickLabel = "View ${station.ident} navaid details",
    ) { open(station) }
    val style = MaterialTheme.typography
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxWidth().then(action).semantics(mergeDescendants = true) {}
            .padding(start = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            Modifier.padding(end = if (station == null) 16.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (outlet.ident.isNotEmpty()) {
                Text(outlet.ident, Modifier.alignByBaseline(), style = style.titleMedium, fontWeight = FontWeight.Bold)
            }
            // Keep compound types such as VOR/DME together when the name wraps.
            Text(outlet.name.replace("/", "/\u2060"), Modifier.weight(1f).alignByBaseline(), style = style.bodyLarge)
            if (station != null) Chevron()
        }
        OutletLine(outlet.radio, outlet.frequencies)
        outlet.tuning?.let { OutletLine(it.label, listOf(it.value)) }
        Text(outlet.location, Modifier.padding(end = 16.dp), style = style.bodyMedium, color = secondary)
    }
}

@Composable
private fun OutletLine(label: String, frequencies: List<String>) {
    if (label.isEmpty() && frequencies.isEmpty()) return
    FlowRow(
        Modifier.fillMaxWidth().padding(end = 16.dp), horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (label.isNotEmpty()) {
            Text(
                label, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Move the group below the label before wrapping individual channels.
        if (frequencies.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (frequency in frequencies) {
                    Text(frequency, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
