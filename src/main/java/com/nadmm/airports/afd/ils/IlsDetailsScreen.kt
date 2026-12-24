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

package com.nadmm.airports.afd.ils

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportDataFooter
import com.nadmm.airports.afd.AirportRemarks
import com.nadmm.airports.afd.AirportSummaryCard
import com.nadmm.airports.afd.Chevron
import com.nadmm.airports.afd.SectionHeading
import com.nadmm.airports.afd.SectionPair
import com.nadmm.airports.afd.runway.RunwayFact
import com.nadmm.airports.afd.runway.TableDivider
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.wx.staleColor

@Composable
internal fun IlsDetailsScreen(data: IlsDetails, localTime: Boolean, notams: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets)) {
        val start = dimensionResource(R.dimen.padding_left)
        val end = dimensionResource(R.dimen.padding_right)
        val wide = booleanResource(R.bool.facility_wide_layout) &&
            maxWidth >= 600.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        LazyColumn(
            Modifier.fillMaxSize().nestedScroll(rememberNestedScrollInteropConnection()),
            contentPadding = PaddingValues(start = start, end = end, bottom = 16.dp),
        ) {
            item("overview") { Overview(data, wide) }
            if (data.localizer != null || data.glideSlope != null) item("guidance") {
                SectionPair(wide && data.localizer != null && data.glideSlope != null, first = {
                    data.localizer?.let { loc ->
                        EquipmentCard(loc) {
                            RunwayFact("Course width", loc.width)
                            RunwayFact("Back course", loc.backCourse)
                        }
                    }
                }) {
                    data.glideSlope?.let { gs ->
                        EquipmentCard(gs) {
                            RunwayFact("Type", gs.type)
                            RunwayFact("Frequency", gs.frequency)
                        }
                    }
                }
            }
            if (data.dme != null || data.markers.isNotEmpty()) item("distance") {
                SectionPair(wide && data.dme != null && data.markers.isNotEmpty(), first = {
                    data.dme?.let { dme -> EquipmentCard(dme) { RunwayFact("Channel", dme.channel) } }
                }) {
                    if (data.markers.isNotEmpty()) Markers(data.markers)
                }
            }
            if (data.remarks.isNotEmpty()) item("remarks") { AirportRemarks(data.remarks) }
            item("notams") {
                TextButton(onClick = notams, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text("View airport NOTAMs")
                    Chevron()
                }
            }
            item("dates") { AirportDataFooter(data.overview, localTime) }
        }
    }
}

@Composable
private fun Overview(data: IlsDetails, wide: Boolean) {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val overview = data.overview
    val now = liveTimeMillis()
    AirportSummaryCard(overview.airport) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                data.identifier?.let { Text(it, style = type.titleMedium, fontWeight = FontWeight.Bold) }
                data.category?.let { Text("CAT\u00a0$it", style = type.titleSmall, color = colors.onSurfaceVariant) }
                data.classification?.let { Text("Class\u00a0$it", style = type.titleSmall, color = colors.onSurfaceVariant) }
            }
            if (!overview.airport.operational) {
                Text(DataUtils.decodeStatus(overview.airport.status), color = colors.error, style = type.labelLarge)
            }
            if (overview.cycleEnd?.let { now >= it } == true) {
                Text("Airport data expired", color = colors.error, style = type.labelLarge)
            }
            val angle = data.glideSlope?.angle
            val channel = data.dme?.channel
            if (wide || data.localizer?.frequency != null || data.course != null) {
                FlowRow(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    data.localizer?.frequency?.let { Reading("Localizer", it, Modifier.padding(end = 12.dp)) }
                    data.course?.let { Reading("Course", it) }
                    if (wide) {
                        angle?.let { Reading("Glide slope", it) }
                        channel?.let { Reading("DME", it) }
                    }
                }
            }
            if (!wide && (angle != null || channel != null)) {
                FlowRow(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    angle?.let { InlineReading("Glide slope", it, Modifier.padding(end = 12.dp)) }
                    channel?.let { InlineReading("DME", it) }
                }
            }
            if (data.warnings.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (part in data.warnings) {
                        val alert = part.status.alert ?: continue
                        AlertChip("${part.name} · ${alert.label}", alert)
                    }
                }
            }
        }
    }
}

@Composable
private fun Reading(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InlineReading(label: String, value: String, modifier: Modifier = Modifier) {
    FlowRow(
        modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun EquipmentCard(component: IlsComponent, content: @Composable () -> Unit) {
    SectionHeading(component.name)
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            content()
            Status(component.status)
        }
    }
}

@Composable
private fun Markers(markers: List<Marker>) {
    SectionHeading("Marker beacons")
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        for ([index, marker] in markers.withIndex()) {
            if (index > 0) TableDivider()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(marker.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                RunwayFact("Identifier", marker.identifier)
                RunwayFact("Name", marker.beacon)
                RunwayFact("Locator frequency", marker.frequency)
                RunwayFact("Distance", marker.distance)
                Status(marker.status)
            }
        }
    }
}

@Composable
private fun Status(status: EquipmentStatus) {
    val alert = status.alert
    if (alert == null) RunwayFact("Database status", status.text)
    else RunwayFact("Database status") { AlertChip(status.text ?: alert.label, alert) }
    RunwayFact("Effective", status.effective)
}

@Composable
private fun AlertChip(text: String, alert: EquipmentAlert) {
    val tint = if (alert == EquipmentAlert.SHUTDOWN) MaterialTheme.colorScheme.error else staleColor()
    Surface(shape = RoundedCornerShape(12.dp), color = tint.copy(alpha = 0.13f), contentColor = tint) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 3.dp), style = MaterialTheme.typography.labelLarge)
    }
}
