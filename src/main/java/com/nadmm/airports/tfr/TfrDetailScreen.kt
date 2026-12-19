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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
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
import kotlinx.coroutines.delay

@Composable
internal fun TfrDetailScreen(
    activity: ActivityBase,
    tfr: Tfr,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
) {
    val restrictions = remember(tfr) {
        (listOf(tfr.restriction) + tfr.instructions).mapNotNull { it.noticeText() }
    }
    val original = remember(tfr) { tfr.text.noticeText() }
    val metadata = remember(tfr, activity.prefShowLocalTime) { metadata(activity, tfr) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("summary") { Summary(activity, tfr) }
        if (restrictions.isNotEmpty()) item("restrictions") {
            Section("Operating restrictions") {
                restrictions.forEachIndexed { index, paragraph ->
                    if (index > 0) Divider()
                    Text(paragraph, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (tfr.areas.isNotEmpty()) {
            item("areas") {
                Text("Affected areas", Modifier.padding(start = 4.dp, top = 4.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium)
            }
            itemsIndexed(tfr.areas, key = { index, _ -> "area-$index" }) { index, area ->
                AreaCard(activity, area, index)
            }
        }
        if (metadata.isNotEmpty()) item("information") {
            Section("Additional information") {
                for ([label, value] in metadata) Field(label, value)
            }
        }
        if (original != null) item("original") {
            Section("Original TFR text", initiallyExpanded = false, actions = {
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

@Composable
private fun Summary(activity: ActivityBase, tfr: Tfr) {
    val colors = MaterialTheme.colorScheme
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(tfr) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000)
        }
    }
    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically) {
                tfr.notamId?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.titleLarge)
                }
                val status = tfr.statusAt(now)
                when (status) {
                    TfrStatus.ACTIVE -> Badge(status.label, colors.errorContainer, colors.onErrorContainer)
                    TfrStatus.UPCOMING -> Badge(status.label, colors.tertiaryContainer, colors.onTertiaryContainer)
                    TfrStatus.EXPIRED -> Badge(status.label, colors.surfaceVariant, colors.onSurfaceVariant)
                }
                tfr.type?.takeIf { it.isNotBlank() }?.let {
                    Badge(it, colors.secondaryContainer, colors.onSecondaryContainer)
                }
                tfr.countdown(now)?.let { Badge(it, colors.primaryContainer, colors.onPrimaryContainer) }
            }
            val name = tfr.name?.takeIf { it.isNotBlank() && it != tfr.notamId }
            val location = tfr.formatLocation()
            if (name != null || location.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (name != null) Text(name, style = MaterialTheme.typography.titleMedium)
                    if (location.isNotBlank()) {
                        Text(location, style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant)
                    }
                }
            }
            Divider()
            Field("Effective", tfr.formatTimeRange(activity))
            if (tfr.minAltitudeFeet != Int.MAX_VALUE || tfr.maxAltitudeFeet != Int.MAX_VALUE) {
                Field("Altitude", tfr.formatAltitudeRange())
            }
        }
    }
}

@Composable
private fun Badge(text: String, background: Color, foreground: Color) {
    Surface(color = background, contentColor = foreground, shape = MaterialTheme.shapes.small) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Section(
    title: String,
    initiallyExpanded: Boolean = true,
    actions: @Composable () -> Unit = {},
    body: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    CardSurface {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ExpandHeader(title, expanded, Modifier.weight(1f)) { expanded = !expanded }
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
private fun AreaCard(activity: ActivityBase, area: TfrArea, index: Int) {
    val name = area.name?.takeIf { it.isNotBlank() } ?: "Area ${index + 1}"
    val singleCircle = area.parts.singleOrNull { !it.excluded }?.circle
    val hasDetails = area.parts.any { it.circle == null || it.circle?.fix != null }
    var expanded by rememberSaveable { mutableStateOf(false) }
    CardSurface {
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp),
                itemVerticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                singleCircle?.radius?.let {
                    Text("${TfrAreaFormat.formatNm(it)} radius", color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleSmall)
                }
            }
            TfrAreaFormat.formatAltitudeRange(area.minAltitude, area.maxAltitude)?.let { Field("Altitude", it) }
            if (area.activeTime != null || area.expireTime != null) {
                Field("Effective", TfrAreaFormat.period(activity, area.activeTime, area.expireTime))
            }
            TfrMapLabels.dailyWindow(area.dailyStart, area.dailyEnd)?.let { [start, end] ->
                Field("Daily", TfrAreaFormat.formatTimeOfDayRange(activity, start, end))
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
                    val radius = circle.radius?.takeIf { !part.excluded && singleCircle == null }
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
