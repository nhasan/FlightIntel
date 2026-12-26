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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.wx.staleColor

@Composable
internal fun AirportRemarks(remarks: List<String>, caution: String? = null) {
    if (remarks.isEmpty()) return
    SectionHeading(if (caution == null) stringResource(R.string.remarks) else "Unassigned remarks")
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (caution != null) {
                Text(caution, style = MaterialTheme.typography.titleSmall, color = staleColor())
            }
            for (remark in remarks) RemarkRow(remark)
        }
    }
}

@Composable
internal fun RemarkRow(remark: String, color: Color = Color.Unspecified) {
    RemarkRow { Text(remark, style = MaterialTheme.typography.bodyMedium, color = color) }
}

@Composable
internal fun RemarkRow(content: @Composable () -> Unit) {
    Row(
        Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
internal fun AirportLinks(
    title: String, links: List<AirportLink>, open: (AirportDestination) -> Unit,
    footer: @Composable (() -> Unit)? = null,
) {
    SectionHeading(title)
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        DetailRows(links, wide = false, dividers = true) { LinkRow(it, open) }
        if (footer != null) {
            Divider()
            footer()
        }
    }
}

/** Keep labels beside their values and keep the reading order the same on rotation. */
@Composable
private fun <T> DetailRows(items: List<T>, wide: Boolean, dividers: Boolean, content: @Composable (T) -> Unit) {
    if (!wide) {
        items.forEachIndexed { index, item ->
            if (dividers && index > 0) Divider()
            content(item)
        }
        return
    }
    DividedColumns {
        Column {
            for (index in items.indices step 2) {
                if (dividers && index > 0) Divider()
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) { content(items[index]) }
                    Column(Modifier.weight(1f)) { items.getOrNull(index + 1)?.let { content(it) } }
                }
            }
        }
    }
}

@Composable
internal fun DividedColumns(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        content()
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
internal fun LinkRow(link: AirportLink, open: (AirportDestination) -> Unit) {
    val destination = link.destination
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val action = if (destination == null) Modifier else Modifier.clickable(role = Role.Button) { open(destination) }
    Row(
        Modifier.fillMaxWidth().then(action).heightIn(min = 48.dp)
            .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(link.title, style = MaterialTheme.typography.bodyLarge)
            if (link.note.isNotEmpty()) Text(link.note, style = MaterialTheme.typography.bodyMedium, color = secondary)
        }
        if (destination != null) Chevron()
    }
}

internal enum class AirportGroup(val title: String) {
    OPERATIONS("Operations"),
    SERVICES("Services"),
    OWNERSHIP("Ownership and contact"),
    ADDITIONAL_REMARKS("Additional remarks"),
    SUN_TIMES("Sunrise and sunset"),
}

internal fun LazyListScope.airportInformation(
    data: AirportDetailsData, wide: Boolean, expanded: Set<AirportGroup>, actions: AirportOverviewActions,
    sun: AirportSunDisplay?, matches: List<RemarkMatch>, query: String?, onQuery: (String?) -> Unit,
    toggle: (AirportGroup) -> Unit,
) {
    // Keep one continuous card while composing only the remarks currently in view.
    val square = CornerSize(0.dp)
    for (group in AirportGroup.entries) {
        val additional = group == AirportGroup.ADDITIONAL_REMARKS
        val solar = group == AirportGroup.SUN_TIMES
        if (additional && data.additionalRemarks.isEmpty()) continue
        item(group) {
            val first = group == AirportGroup.OPERATIONS
            if (first) SectionHeading(stringResource(R.string.airport_information))
            val shape = when {
                first -> MaterialTheme.shapes.medium.copy(bottomStart = square, bottomEnd = square)
                solar -> MaterialTheme.shapes.medium.copy(topStart = square, topEnd = square)
                else -> RectangleShape
            }
            Card(Modifier.fillMaxWidth(), shape = shape, colors = facilityCardColors()) {
                if (!first) Divider()
                val open = group in expanded
                val summary = when {
                    !solar -> null
                    sun == null -> "Airport coordinates unavailable"
                    open -> null
                    else -> sun.summary
                }
                val onToggle = { toggle(group) }
                ExpandableAirportSection(
                    group.title, open, onToggle.takeUnless { solar && sun == null },
                    revealOnExpand = !additional, summary = summary, stackSummary = !wide,
                    count = if (additional) data.additionalRemarks.size else null,
                ) {
                    when (group) {
                        AirportGroup.OPERATIONS -> {
                            Facts(data.operations, wide)
                            Divider()
                            AttendanceContent(data.attendance)
                        }
                        AirportGroup.SERVICES -> AirportServicesContent(data.services, wide, actions)
                        AirportGroup.OWNERSHIP -> AirportOwnershipContent(data.ownership, wide, actions.dial)
                        AirportGroup.ADDITIONAL_REMARKS -> if (data.additionalRemarks.size >= MIN_REMARKS_FOR_FIND) {
                            RemarkFind(data.additionalRemarks.size, matches.size, query, onQuery)
                        }
                        AirportGroup.SUN_TIMES -> if (sun != null) AirportSunTimesContent(sun, wide)
                    }
                }
            }
        }
        if (additional) {
            items(matches, key = { "remark-${it.index}" }) { match ->
                AdditionalRemark(match, last = match.index == matches.last().index)
            }
        }
    }
}

@Composable
internal fun AirportInfoHeading(title: String) {
    Text(
        title, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 3.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
    )
}

@Composable
private fun AttendanceContent(attendance: AirportAttendance) {
    val title = stringResource(R.string.airport_attendance)
    val summary = attendance.summary
    Column(Modifier.fillMaxWidth().padding(top = if (summary == null) 0.dp else 6.dp, bottom = 6.dp)) {
        if (summary != null) {
            FactRow(title, summary)
        } else {
            AirportInfoHeading(title)
            for (schedule in attendance.schedules) {
                if (schedule.period != null) {
                    FactRow(schedule.period, schedule.hours)
                } else {
                    Text(
                        schedule.hours, Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
        if (attendance.remarks.isNotEmpty()) {
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (remark in attendance.remarks) RemarkRow(remark, MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun ExpandableAirportSection(
    title: String, expanded: Boolean, toggle: (() -> Unit)?, revealOnExpand: Boolean = true,
    summary: String? = null, count: Int? = null, compact: Boolean = false, stackSummary: Boolean = false,
    content: @Composable () -> Unit,
) {
    val requester = remember { BringIntoViewRequester() }
    // Only a tap should move the list. Restoring several open groups must leave the reader's place intact.
    var reveal by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(requester)) {
        val action = if (toggle == null) Modifier else Modifier.clickable(role = Role.Button) {
            reveal = !expanded && revealOnExpand
            toggle()
        }.semantics {
            stateDescription = if (expanded) "Expanded" else "Collapsed"
        }
        val paddingEnd = if (compact && toggle != null) 10.dp else 16.dp
        Row(
            Modifier.fillMaxWidth().then(action).semantics(mergeDescendants = true) { heading() }
                .heightIn(min = if (compact) 48.dp else 52.dp)
                .padding(start = 16.dp, end = paddingEnd, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (summary == null) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (count != null) {
                    Text(
                        count.toString(), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                FlowRow(
                    Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                    maxItemsInEachRow = if (stackSummary) 1 else 2,
                ) {
                    Text(
                        title, Modifier.padding(end = 8.dp),
                        style = if (compact) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        summary, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (toggle != null) {
                Icon(
                    painterResource(R.drawable.ic_outline_expand_more_24), null,
                    Modifier.size(20.dp).rotate(if (expanded) 180f else 0f), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (expanded && toggle != null) {
            Divider()
            content()
            LaunchedEffect(Unit) {
                if (reveal) {
                    reveal = false
                    requester.bringIntoView()
                }
            }
        }
    }
}

@Composable
internal fun Facts(facts: List<AirportFact>, wide: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        DetailRows(facts, wide, dividers = false) { fact ->
            FactRow(fact.label, fact.value, fact.note)
        }
    }
}

@Composable
internal fun FactRow(label: String, value: String, note: String = "", onClick: (() -> Unit)? = null) {
    if (value.isBlank()) return
    val action = if (onClick == null) Modifier else {
        Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp)
    }
    Column(
        Modifier.fillMaxWidth().then(action).semantics(mergeDescendants = true) {}
            .padding(start = 16.dp, end = if (onClick == null) 16.dp else 10.dp, top = 5.dp, bottom = 5.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        FlowRow(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label, Modifier.padding(end = 12.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                if (onClick != null) Chevron()
            }
        }
        if (note.isNotEmpty()) Text(note, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun HomeAirportCard(home: AirportHome, open: (AirportDestination) -> Unit) {
    SectionHeading(stringResource(R.string.home_airport))
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        when (home) {
            AirportHome.Unset -> LinkRow(AirportLink("Set home airport", AirportDetailPage.SETTINGS), open)
            AirportHome.Here -> LinkRow(AirportLink("This is your home airport", null), open)
            is AirportHome.Missing -> LinkRow(
                AirportLink("Home airport ${home.code} not found", AirportDetailPage.SETTINGS, "Open settings"), open,
            )
            is AirportHome.NoPosition -> LinkRow(AirportLink("Distance from ${home.code} unavailable", null), open)
            is AirportHome.Route -> Facts(home.facts)
        }
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
