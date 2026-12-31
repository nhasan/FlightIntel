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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.screenLayout

/** Keep the grid in place when switching services. Only the assignments below it change. */
@Composable
internal fun FrequencyGrid(frequencies: List<AirportFrequency>, selected: String?, select: (String?) -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    var reveal by remember { mutableStateOf(false) }
    val open = frequencies.find { it.service == selected && it.assignments.isNotEmpty() }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(requester)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(8.dp)) {
            val text = rememberTextMeasurer()
            val type = MaterialTheme.typography
            val density = LocalDensity.current
            val cellWidth = remember(text, type, density, frequencies) {
                frequencies.maxOf {
                    val arrow = if (it.assignments.isEmpty()) 0 else with(density) { 22.dp.roundToPx() }
                    maxOf(
                        text.measure(it.service, type.bodySmall).size.width,
                        text.measure(it.value, type.titleMedium).size.width + arrow,
                    )
                } + with(density) { 16.dp.roundToPx() }
            }
            val capacity = (constraints.maxWidth / cellWidth).coerceAtLeast(1)
            val count = frequencies.size
            val columns = if (screenLayout.isWide && capacity >= count) {
                count
            } else minOf(capacity, 3, count)
            Column {
                for (start in frequencies.indices step columns) {
                    Row(Modifier.fillMaxWidth()) {
                        repeat(columns) { index ->
                            Box(Modifier.weight(1f)) {
                                val item = frequencies.getOrNull(start + index) ?: return@Box
                                FrequencyCell(item, item == open) {
                                    reveal = item != open
                                    select(if (item == open) null else item.service)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (open != null) {
            FrequencyAssignments(open)
            LaunchedEffect(open.service) {
                if (reveal) {
                    reveal = false
                    requester.bringIntoView()
                }
            }
        }
    }
}

@Composable
private fun FrequencyCell(item: AirportFrequency, expanded: Boolean, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val layout = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 4.dp)
    if (item.assignments.isEmpty()) {
        Column(Modifier.semantics(mergeDescendants = true) {}.then(layout), verticalArrangement = Arrangement.Center) {
            FrequencyServiceName(item.service, MaterialTheme.typography.bodySmall, colors.onSurfaceVariant)
            Text(item.value, style = MaterialTheme.typography.titleMedium)
        }
        return
    }
    Surface(
        onClick = toggle,
        modifier = Modifier.semantics {
            role = Role.Button
            stateDescription = if (expanded) "Expanded" else "Collapsed"
            onClick(label = if (expanded) "Collapse" else "Expand", action = null)
        },
        shape = MaterialTheme.shapes.medium,
        color = if (expanded) colors.primaryContainer else Color.Transparent,
        contentColor = if (expanded) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Column(layout, verticalArrangement = Arrangement.Center) {
            FrequencyServiceName(
                item.service, style = MaterialTheme.typography.bodySmall,
                color = if (expanded) colors.onPrimaryContainer else colors.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    item.value, Modifier.clearAndSetSemantics {
                        contentDescription = "${item.assignments.size} frequencies"
                    }, style = MaterialTheme.typography.titleMedium,
                )
                Icon(
                    painterResource(R.drawable.ic_outline_expand_more_24), null,
                    Modifier.size(18.dp).rotate(if (expanded) 180f else 0f),
                )
            }
        }
    }
}

@Composable
internal fun FrequencyServiceName(service: String, style: TextStyle, color: Color = Color.Unspecified) {
    val title = frequencyTitle(service)
    if (title == service) {
        Text(service, style = style, color = color)
        return
    }
    BoxWithConstraints {
        val fits = rememberTextMeasurer().measure(title, style).size.width <= constraints.maxWidth
        Text(if (fits) title else service, style = style, color = color)
    }
}

@Composable
private fun FrequencyAssignments(item: AirportFrequency) {
    val hasLabels = item.assignments.any { it.purpose.isNotEmpty() }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            item.title, Modifier.semantics { heading() },
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        for (assignment in item.assignments) {
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasLabels) {
                    Text(assignment.purpose, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
                Text(assignment.frequency, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
