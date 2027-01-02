/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.tfr.TfrList.TfrAreaPart
import com.nadmm.airports.tfr.TfrList.TfrVertex
import com.nadmm.airports.tfr.TfrList.TfrVertexType
import com.nadmm.airports.ui.ExpandableHeader
import com.nadmm.airports.ui.ReportActions
import com.nadmm.airports.utils.TimeUtils
import kotlinx.serialization.Serializable
import java.time.ZoneId

@Serializable
internal data class TfrDetailSections(
    val information: Boolean = true,
    val operating: Boolean = true,
    val originalOpen: Boolean = false,
    val boundaries: Set<Int> = emptySet(),
) {
    fun toggleBoundary(index: Int) =
        copy(boundaries = if (index in boundaries) boundaries - index else boundaries + index)
}

@Composable
internal fun TfrDetailScreen(
    activity: ActivityBase,
    content: TfrDetailContent,
    now: Long,
    scroll: LazyListState,
    context: TfrDetailContext,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    sections: TfrDetailSections,
    onSectionsChange: (TfrDetailSections) -> Unit,
    focused: TfrArea?,
    onMap: (TfrArea) -> Unit,
) {
    (val tfr, val text, val paragraphs, val mappedAreas) = content
    (val restrictions, val original) = text
    val metadata = remember(tfr, activity.prefShowLocalTime) { metadata(activity, tfr) }
    (val information, val operating, val originalOpen, val boundaries) = sections
    val info = @Composable {
        Section("Additional information", information, toggle = {
            onSectionsChange(sections.copy(information = !information))
        }) {
            for ((val label = first, val value = second) in metadata) Field(label, value)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = metadata.isNotEmpty() && maxWidth >= 600.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val separateInfo = !wide && metadata.isNotEmpty()
        val summary = @Composable {
            Summary(activity, content, now, context, jump = scroll::requestScrollToItem, original = {
                onSectionsChange(sections.copy(originalOpen = true))
                scroll.requestScrollToItem(content.originalIndex(separateInfo))
            })
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            state = scroll,
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item("summary") {
                if (wide) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) { summary() }
                    Column(Modifier.weight(1f)) { info() }
                } else summary()
            }
            if (content.hasRestrictions) item("restrictions") {
                Section("Operating restrictions", operating, toggle = {
                    onSectionsChange(sections.copy(operating = !operating))
                }) {
                    restrictions.forEachIndexed { index, paragraph ->
                        if (index > 0) Divider()
                        Text(paragraph, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (paragraphs.isNotEmpty()) {
                        if (restrictions.isNotEmpty()) Divider()
                        DecodedNotice(paragraphs)
                    }
                }
            }
            if (tfr.areas.isNotEmpty()) {
                item("areas") {
                    Text("Affected areas", Modifier.padding(start = 4.dp, top = 4.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium)
                }
                itemsIndexed(tfr.areas, key = { index, _ -> "area-$index" }) { index, area ->
                    val areaSchedules = remember(tfr, area) { tfr.schedules(area) }
                    AreaCard(
                        activity, area, areaSchedules, now, selected = area === focused,
                        expanded = index in boundaries, toggle = { onSectionsChange(sections.toggleBoundary(index)) },
                        onMap = if (area in mappedAreas) ({ onMap(area) }) else null,
                    )
                }
            }
            if (separateInfo) item("information") { info() }
            if (original != null) item("original") {
                Section("Original TFR text", originalOpen, toggle = {
                    onSectionsChange(sections.copy(originalOpen = !originalOpen))
                }, actions = {
                    ReportActions(
                        "Copy original TFR text", "Share original TFR text",
                        onCopy = { onCopy(original) }, onShare = { onShare(original) },
                    )
                }) {
                    SelectionContainer {
                        Text(original, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item("warning") {
                Text(stringResource(R.string.tfr_warning),
                    Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DecodedNotice(paragraphs: List<TfrParagraph>) {
    val typography = MaterialTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (paragraph in paragraphs) {
            (val marker, val heading, val text) = paragraph
            when {
                heading -> Text(text, Modifier.padding(top = 4.dp).semantics { heading() },
                    style = typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                marker != null -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(marker, Modifier.widthIn(min = 22.dp), style = typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                    Text(text, style = typography.bodyMedium)
                }
                else -> Text(text, style = typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Summary(
    activity: ActivityBase, content: TfrDetailContent, now: Long, context: TfrDetailContext,
    jump: (Int) -> Unit, original: () -> Unit,
) {
    (val tfr, val schedules) = content
    val whole = schedules.timingAt(now)
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (context.scopes.isNotEmpty()) Label("Entire TFR")
            TfrHeader(tfr, whole, now, distance = context.distance)
            Divider()
            Field("Effective", tfr.formatTimeRange(activity))
            val extra = remember(tfr, schedules) {
                if (tfr.areas.isEmpty()) schedules else schedules - tfr.schedules(tfr.areas).toSet()
            }
            if (schedules.size > 1 && extra.isNotEmpty()) {
                ScheduleFields(activity, extra, now)
            } else {
                schedules.label(activity, now)?.let { Field("Schedule", it) }
            }
            if (tfr.minAltitudeFeet != Int.MAX_VALUE || tfr.maxAltitudeFeet != Int.MAX_VALUE) {
                Field("Altitude", tfr.formatAltitudeRange())
            }
            for ((val title = label, val scoped = hit) in context.scopes) {
                Divider()
                val timing = scoped.timingAt(now)
                val zone = if (activity.prefShowLocalTime) ZoneId.systemDefault() else ZoneId.of("UTC")
                val boundary = timing.distinctBoundary(whole, zone)
                val areas = scoped.shapes.linkedAreas()
                val label = areas.joinToString(", ") { it.label }
                Label(if (label.isBlank()) title else "$title · $label")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(timing.status, compact = true)
                    if (boundary != null) Text(boundary, style = MaterialTheme.typography.bodyMedium)
                    else CountdownBadge(timing, now, compact = true)
                    areas.singleOrNull()?.let { area ->
                        TextButton(onClick = { jump(content.firstArea + tfr.areas.indexOf(area)) }) {
                            Text("View ${area.label}")
                        }
                    }
                }
            }
            if (tfr.areas.isNotEmpty() || content.text.original != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (tfr.areas.isNotEmpty()) {
                        TextButton(onClick = { jump(content.areaHeading) }) {
                            Text("Affected areas (${tfr.areas.size})")
                        }
                    }
                    if (content.text.original != null) TextButton(onClick = original) { Text("Original text") }
                }
            }
        }
    }
}

@Composable
private fun Section(
    title: String,
    expanded: Boolean,
    toggle: () -> Unit,
    actions: @Composable () -> Unit = {},
    body: @Composable ColumnScope.() -> Unit,
) {
    CardSurface {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TfrSectionHeader(title, expanded, Modifier.weight(1f), toggle)
            actions()
        }
        if (expanded) {
            Column(Modifier.padding(top = 2.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = body)
        }
    }
}

@Composable
private fun TfrSectionHeader(title: String, expanded: Boolean, modifier: Modifier = Modifier, toggle: () -> Unit) {
    ExpandableHeader(expanded, toggle, modifier, contentPadding = PaddingValues(vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun CardSurface(selected: Boolean = false, body: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = if (selected) Modifier.semantics { this.selected = true } else Modifier,
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), content = body)
    }
}

@Composable
private fun Field(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Label(label)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Divider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun ScheduleFields(activity: ActivityBase, schedules: List<TfrSchedule>, now: Long) {
    schedules.forEachIndexed { index, schedule ->
        Field("Window ${index + 1}", schedule.description(activity, now).joinToString("\n"))
    }
}

@Composable
private fun AreaCard(
    activity: ActivityBase, area: TfrArea, schedules: List<TfrSchedule>, now: Long,
    selected: Boolean, expanded: Boolean, toggle: () -> Unit, onMap: (() -> Unit)?,
) {
    val timing = schedules.timingAt(now)
    val hasDetails = area.parts.any { it.circle == null || it.circle?.fix != null }
    CardSurface(selected) {
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(area.label, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    StatusBadge(timing.status, compact = true)
                    CountdownBadge(timing, now, compact = true)
                }
                if (onMap != null) {
                    TextButton(
                        onClick = onMap,
                        modifier = Modifier.semantics { onClick(label = "Show ${area.label} on map", action = null) },
                    ) { Text("Show on map") }
                }
            }
            TfrAreaFormat.formatAltitudeRange(area.minAltitude, area.maxAltitude)?.let { Field("Altitude", it) }
            if (schedules.size > 1) {
                ScheduleFields(activity, schedules, now)
            } else {
                if (area.activeTime != null || area.expireTime != null) {
                    Field("Effective", TfrAreaFormat.period(activity, area.activeTime, area.expireTime))
                }
                schedules.label(activity, now)?.let { Field("Schedule", it) }
            }
        }
        if (hasDetails) {
            Divider()
            TfrSectionHeader("Boundary details", expanded, toggle = toggle)
        }
        // Keep circle centers and exclusions visible even with the technical details folded.
        for (part in area.parts) {
            val circle = part.circle
            if (!part.excluded && circle == null && !expanded) continue
            Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (part.excluded) {
                    Divider()
                    val radius = circle?.radius?.let { TfrAreaFormat.formatNm(it) + " radius" }
                    Text("Excluding " + (radius ?: if (circle != null) "circle" else "polygon"),
                        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
                if (circle != null) {
                    val radius = circle.radius?.takeUnless { part.excluded }
                    Label(radius?.let { "Center · ${TfrAreaFormat.formatNm(it)} radius" } ?: "Center")
                    Coordinates(circle, showFix = expanded)
                } else if (expanded) {
                    Boundary(part)
                }
            }
        }
    }
}

@Composable
private fun Boundary(part: TfrAreaPart) {
    val vertices = remember(part) { part.closedBoundary() }
    vertices.forEachIndexed { index, vertex ->
        val label = when (vertex.type) {
            TfrVertexType.CIRCLE -> "Center"
            TfrVertexType.POINT -> if (index == 0) "From" else "To"
            TfrVertexType.ARC_CW -> "Clockwise arc center"
            TfrVertexType.ARC_CCW -> "Counter-clockwise arc center"
        }
        val radius = vertex.radius?.let { "${TfrAreaFormat.formatNm(it)} radius" }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Label(listOfNotNull(label, radius).joinToString(" · "))
            Coordinates(vertex, showFix = true)
        }
    }
}

@Composable
private fun Coordinates(vertex: TfrVertex, showFix: Boolean) {
    Text(TfrAreaFormat.formatCoordinates(vertex.latitude, vertex.longitude),
        fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
    if (showFix) vertex.fix?.let {
        Text(TfrAreaFormat.formatFix(it), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun metadata(activity: ActivityBase, tfr: Tfr): List<Pair<String, String>> = buildList {
    fun field(label: String, vararg values: String?) {
        val text = values.filterNotNull().filter { it.isNotBlank() }.joinToString(" · ")
        if (text.isNotEmpty()) add(label to text)
    }
    field("Reason", tfr.reason)
    field("Authority", tfr.authority)
    field(tfr.facilityType?.takeIf { it.isNotBlank() } ?: "Facility",
        tfr.facility?.takeUnless { it == "Not" }, tfr.facilityName)
    field("Replaces", tfr.replacedNotamId, tfr.replacedReason)
    if (tfr.createTime != Long.MAX_VALUE) field("Created", TimeUtils.formatDateTimeYear(activity, tfr.createTime))
    if (tfr.modifyTime != Long.MAX_VALUE && tfr.modifyTime != tfr.createTime) {
        field("Modified", TimeUtils.formatDateTimeYear(activity, tfr.modifyTime))
    }
}
