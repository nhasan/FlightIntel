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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.ExpandableSection
import com.nadmm.airports.ui.SearchFieldState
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
internal fun AirportLinkCard(title: String, content: @Composable () -> Unit) {
    SectionHeading(title)
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) { content() }
}

@Composable
internal fun LinkRows(links: List<AirportLink>, open: (AirportDestination) -> Unit) {
    DetailRows(links, wide = false, dividers = true) { LinkRow(it, open) }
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

internal val AirportRowPadding = PaddingValues(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)

@Composable
internal fun LinkRow(link: AirportLink, open: (AirportDestination) -> Unit) {
    val destination = link.destination
    val action = if (destination == null) Modifier else Modifier.clickable(role = Role.Button) { open(destination) }
    ListItem(
        modifier = action.heightIn(min = 48.dp),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        contentPadding = AirportRowPadding,
        verticalAlignment = Alignment.CenterVertically,
        supportingContent = if (link.note.isEmpty()) null else { { Text(link.note) } },
        trailingContent = if (destination == null) null else { { Chevron() } },
    ) { Text(link.title) }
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
    sun: AirportSunDisplay?, matches: List<RemarkMatch>, remarkSearch: SearchFieldState, revealRemarks: () -> Unit,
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
                ExpandableSection(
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
                            RemarkFind(data.additionalRemarks.size, matches.size, remarkSearch, revealRemarks)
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
    SectionHeading(stringResource(R.string.home_airport)) {
        if (home != AirportHome.Unset && home !is AirportHome.Missing) {
            SectionAction("Change home") { open(AirportDetailPage.SETTINGS) }
        }
    }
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
