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

package com.nadmm.airports.afd.communications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.afd.AirportRemarks
import com.nadmm.airports.afd.FrequencyServiceName
import com.nadmm.airports.afd.SectionHeading
import com.nadmm.airports.afd.SectionPair
import com.nadmm.airports.ui.facilityCardColors

internal fun LazyListScope.frequencyContent(data: Communications, wide: Boolean, expanded: MutableState<Set<String>>) {
    val local = data.frequencies[FrequencySection.LOCAL]
    val approach = data.frequencies[FrequencySection.APPROACH]
    val centers = data.frequencies[FrequencySection.CENTER]
    val emergency = data.frequencies[FrequencySection.EMERGENCY]
    val alongside = wide && local != null && (data.hours.isNotEmpty() || emergency != null)
    if (local != null || data.hours.isNotEmpty()) item("local") {
        SectionPair(alongside, first = {
            local?.let { FrequencyCard(FrequencySection.LOCAL, it) }
        }) {
            if (data.hours.isNotEmpty()) HoursCard(data.hours)
            if (alongside && emergency != null) FrequencyCard(FrequencySection.EMERGENCY, emergency)
        }
    }
    if (approach != null || centers != null) item("control") {
        SectionPair(wide && approach != null && centers != null, first = {
            approach?.let { FrequencyCard(FrequencySection.APPROACH, it) }
        }) {
            centers?.let { FrequencyCard(FrequencySection.CENTER, it) }
        }
    }
    if (!alongside && emergency != null) item("emergency") { FrequencyCard(FrequencySection.EMERGENCY, emergency) }
    for (section in listOf(FrequencySection.AIRSPACE, FrequencySection.ADDITIONAL, FrequencySection.UHF)) {
        val groups = data.frequencies[section] ?: continue
        item(section.name) {
            AdditionalCard(section.title, groups.sumOf { it.assignments.size }, expanded) { FrequencyRows(groups) }
        }
    }
    if (data.remarks.isNotEmpty()) item("remarks") { AirportRemarks(data.remarks) }
}

@Composable
private fun FrequencyCard(section: FrequencySection, groups: List<FrequencyGroup>) {
    SectionHeading(section.title)
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) { FrequencyRows(groups) }
}

@Composable
private fun FrequencyRows(groups: List<FrequencyGroup>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val stacked = maxWidth < 320.dp * scale
        val narrow = maxWidth < 440.dp * scale
        val labelWidth = (maxWidth * 0.26f).coerceIn(88.dp * scale, 160.dp * scale)
        Column(Modifier.fillMaxWidth()) {
            for ([index, group] in groups.withIndex()) {
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val hasDetails = group.assignments.any { it.purpose.isNotBlank() }
                val padding = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                val longNote = narrow && group.assignments.any { it.purpose.length > 46 }
                if ((stacked && hasDetails) || longNote) {
                    StackedAssignments(group, padding)
                } else {
                    Row(padding, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ServiceName(group, if (hasDetails) Modifier.width(labelWidth) else Modifier.weight(1f))
                        Assignments(group, if (hasDetails) Modifier.weight(1f) else Modifier)
                    }
                }
            }
        }
    }
}

@Composable
private fun StackedAssignments(group: FrequencyGroup, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ([index, assignment] in group.assignments.withIndex()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    if (index == 0) ServiceName(group, Modifier.weight(1f))
                    FrequencyValue(assignment.frequency)
                }
                if (assignment.purpose.isNotBlank()) Purpose(assignment.purpose)
            }
        }
    }
}

@Composable
private fun ServiceName(group: FrequencyGroup, modifier: Modifier = Modifier) {
    Column(modifier) {
        FrequencyServiceName(group.label, style = MaterialTheme.typography.titleSmall)
        if (group.facility.isNotBlank()) {
            Text(
                group.facility, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Assignments(group: FrequencyGroup, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
        for (assignment in group.assignments) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (assignment.purpose.isNotBlank()) {
                    Purpose(assignment.purpose, Modifier.weight(1f).alignByBaseline())
                }
                FrequencyValue(assignment.frequency, Modifier.alignByBaseline())
            }
        }
    }
}

@Composable
private fun FrequencyValue(value: String, modifier: Modifier = Modifier) {
    Text(value, modifier, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Purpose(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun HoursCard(hours: List<ServiceHours>) {
    SectionHeading("ATC hours")
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        for ([index, entry] in hours.withIndex()) {
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val padding = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
            val type = MaterialTheme.typography
            if (entry.seasons.isNotEmpty()) {
                Column(padding, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(entry.service, style = type.titleSmall)
                    for (season in entry.seasons) {
                        FlowRow(
                            Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                            horizontalArrangement = Arrangement.SpaceBetween,
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(season.period, Modifier.padding(end = 12.dp), style = type.bodyMedium)
                            Text(season.hours, style = type.bodyMedium, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            } else if (entry.display.length > 16) {
                Column(padding.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(entry.service, style = type.titleSmall)
                    Text(entry.display, style = type.bodyMedium)
                }
            } else {
                Row(padding.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(entry.service, Modifier.weight(1f), style = type.bodyMedium)
                    Text(entry.display, textAlign = TextAlign.End, style = type.bodyMedium)
                }
            }
        }
    }
}
