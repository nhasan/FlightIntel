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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.tfr.TfrList.TfrAreaPart
import com.nadmm.airports.tfr.TfrList.TfrVertex
import com.nadmm.airports.tfr.TfrList.TfrVertexType
import com.nadmm.airports.utils.TimeUtils
import java.time.ZoneId

@Composable
internal fun TfrDetailScreen(
    activity: ActivityBase,
    content: TfrDetailContent,
    now: Long,
    scroll: LazyListState,
    context: TfrDetailContext,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onMap: (TfrArea) -> Unit,
) {
    (val tfr, val text, val paragraphs, val mappedAreas) = content
    (val restrictions, val original) = text
    val metadata = remember(tfr, activity.prefShowLocalTime) { metadata(activity, tfr) }
    var information by rememberSaveable { mutableStateOf(true) }
    var operating by rememberSaveable { mutableStateOf(true) }
    var originalOpen by rememberSaveable { mutableStateOf(false) }
    val info = @Composable {
        Section("Additional information", information, { information = !information }) {
            for ([label, value] in metadata) Field(label, value)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = metadata.isNotEmpty() && maxWidth >= 600.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val separateInfo = !wide && metadata.isNotEmpty()
        val summary = @Composable {
            Summary(activity, content, now, context, jump = scroll::requestScrollToItem, original = {
                originalOpen = true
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
                Section("Operating restrictions", operating, { operating = !operating }) {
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
                itemsIndexed(tfr.areas, key = { index, _ -> "area-$index" }) { _, area ->
                    val areaSchedules = remember(tfr, area) { tfr.schedules(area) }
                    AreaCard(activity, area, areaSchedules, now, if (area in mappedAreas) ({ onMap(area) }) else null)
                }
            }
            if (separateInfo) item("information") { info() }
            if (original != null) item("original") {
                Section("Original TFR text", originalOpen, { originalOpen = !originalOpen }, actions = {
                    val tint = MaterialTheme.colorScheme.onSurfaceVariant
                    IconButton(onClick = { onCopy(original) }) {
                        Icon(painterResource(R.drawable.ic_outline_content_copy_24), "Copy original TFR text", tint = tint)
                    }
                    IconButton(onClick = { onShare(original) }) {
                        Icon(painterResource(R.drawable.ic_outline_share_24), "Share original TFR text", tint = tint)
                    }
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
            for ([title, scoped] in context.scopes) {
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
            ExpandHeader(title, expanded, Modifier.weight(1f), toggle)
            actions()
        }
        if (expanded) {
            Column(Modifier.padding(top = 2.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = body)
        }
    }
}

@Composable
private fun ExpandHeader(title: String, expanded: Boolean, modifier: Modifier, toggle: () -> Unit) {
    Row(
        modifier.clickable(role = Role.Button, onClick = toggle)
            .semantics {
                heading()
                stateDescription = if (expanded) "Expanded" else "Collapsed"
            }
            .heightIn(min = 48.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Icon(painterResource(R.drawable.ic_outline_expand_more_24), null,
            Modifier.rotate(if (expanded) 180f else 0f))
    }
}

@Composable
private fun CardSurface(body: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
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
    activity: ActivityBase, area: TfrArea, schedules: List<TfrSchedule>, now: Long, onMap: (() -> Unit)?,
) {
    val timing = schedules.timingAt(now)
    val hasDetails = area.parts.any { it.circle == null || it.circle?.fix != null }
    var expanded by rememberSaveable { mutableStateOf(false) }
    CardSurface {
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
            ExpandHeader("Boundary details", expanded, Modifier.fillMaxWidth()) { expanded = !expanded }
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
