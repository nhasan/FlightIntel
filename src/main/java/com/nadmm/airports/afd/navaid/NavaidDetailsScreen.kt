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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportDataFooter
import com.nadmm.airports.afd.AirportRemarks
import com.nadmm.airports.afd.Chevron
import com.nadmm.airports.afd.SectionHeading
import com.nadmm.airports.afd.SectionPair
import com.nadmm.airports.afd.headerWarning
import com.nadmm.airports.afd.navaid.map.NavaidIcon
import com.nadmm.airports.afd.navaid.map.NavaidSymbol
import com.nadmm.airports.afd.runway.RunwayFact
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.screenInsets

@Composable
internal fun NavaidDetailsScreen(data: NavaidDetails, localTime: Boolean, notams: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(screenInsets)) {
        val wide = booleanResource(R.bool.facility_wide_layout) &&
            maxWidth >= 600.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val station = data.navaid
        val warning = data.overview.headerWarning(liveTimeMillis())
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = dimensionResource(R.dimen.padding_left), end = dimensionResource(R.dimen.padding_right),
                top = 12.dp, bottom = 16.dp,
            ),
        ) {
            item("summary") { NavaidSummary(data, wide, warning, notams) }
            item("information") {
                val pair = data.facts.isNotEmpty() && (data.outlets.isNotEmpty() || data.remarks.lines.isNotEmpty())
                SectionPair(wide && pair, first = {
                    if (data.facts.isNotEmpty()) {
                        SectionHeading("Facility information")
                        Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                                for ([label, value] in data.facts) RunwayFact(label, value)
                            }
                        }
                    }
                }) {
                    if (data.outlets.isNotEmpty()) Communications(data.outlets)
                    val caution = if (data.remarks.shared) {
                        "Several ${station.type} facilities share ${station.ident}. " +
                            "These remarks may refer to another location."
                    } else null
                    AirportRemarks(data.remarks.lines, caution)
                }
            }
            item("dates") { AirportDataFooter(data.overview, localTime) }
        }
    }
}

@Composable
private fun NavaidSummary(data: NavaidDetails, wide: Boolean, warning: String, notams: () -> Unit) {
    val station = data.navaid
    val code = data.overview.airport.code
    val style = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 4.dp)) {
            SectionPair(wide, first = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NavaidIcon(NavaidSymbol.forType(station.type))
                    Column(Modifier.weight(1f)) {
                        Row(
                            Modifier.semantics(mergeDescendants = true) { heading() },
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(station.ident, Modifier.alignByBaseline(), style = style.titleLarge, fontWeight = FontWeight.Bold)
                            Text(station.name, Modifier.alignByBaseline(), style = style.titleLarge)
                        }
                        Text(
                            listOf(station.type, data.cityState).filter(String::isNotEmpty).joinToString(" · "),
                            style = style.bodyMedium, color = colors.onSurfaceVariant,
                        )
                        Morse(station)
                    }
                }
                if (station.frequency != null || station.channel != null) {
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        station.frequency?.let {
                            Text(it, Modifier.padding(end = 8.dp), style = style.titleLarge, fontWeight = FontWeight.SemiBold)
                        }
                        station.channelLabel?.let { Text(it, style = style.titleMedium) }
                    }
                }
            }) {
                FlowRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    data.use?.let { Text(it, style = style.bodyMedium, color = colors.onSurfaceVariant) }
                    data.elevation?.let { Text(it, style = style.bodyMedium, color = colors.onSurfaceVariant) }
                }
                RunwayFact("From $code", station.location)
                RunwayFact("Radial to $code", station.radialLabel)
                if (warning.isNotEmpty()) Text("$code · $warning", color = colors.error, style = style.labelLarge)
                if (station.type.isNotBlank()) TextButton(onClick = notams, modifier = Modifier.fillMaxWidth()) {
                    Text("View NOTAMs")
                    Chevron()
                }
            }
        }
    }
}

@Composable
private fun Communications(outlets: List<RadioOutlet>) {
    SectionHeading("Communications")
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            for (outlet in outlets) {
                RunwayFact(outlet.name) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (frequency in outlet.frequencies) Text(frequency, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}
