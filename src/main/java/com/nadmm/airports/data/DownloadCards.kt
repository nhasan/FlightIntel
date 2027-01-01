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

package com.nadmm.airports.data

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.ScreenPadding
import com.nadmm.airports.ui.TextBadge
import com.nadmm.airports.ui.TooltipIconButton
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.wx.staleColor

@Composable
internal fun RequestedDatabase(
    focus: DatabaseFocus, airport: String?, view: DownloadDisplay, dates: DownloadDates,
    download: (List<DatabaseFile>) -> Unit,
) {
    val offer = focus.offer
    val current = focus.status == EditionStatus.CURRENT
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(focus.type.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                when {
                    focus.status == null -> DownloadBadge("Missing", MaterialTheme.colorScheme.onSurfaceVariant)
                    focus.status == EditionStatus.EXPIRED && offer != null ->
                        DownloadBadge("Installed copy expired", MaterialTheme.colorScheme.error)
                    else -> StatusLabel(focus.status)
                }
            }
            DatabaseDetails(focus.type, airport, replacement = offer != null && focus.status == EditionStatus.EXPIRED)
            val cycle = (offer ?: focus.installed)?.cycle
            if (cycle != null) {
                if (dates.now < cycle.start) {
                    Secondary(if (offer == null) "Upcoming edition installed. It isn’t effective yet."
                        else "Only an upcoming edition is available. It won’t be usable until it takes effect.")
                }
                CycleDates(cycle, dates)
            } else if (!view.checking && view.checked) {
                Secondary("No current edition is available.")
            }
            if (offer != null) {
                val label = when {
                    view.retry == listOf(offer) -> view.retryLabel
                    dates.now < offer.cycle.start -> "Download upcoming edition"
                    focus.status == EditionStatus.DAMAGED -> "Download again"
                    current -> "Download update"
                    else -> "Download database"
                }
                Button(
                    onClick = { download(listOf(offer)) }, enabled = !view.state.busy && !view.offline,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("$label · ${formatBytes(offer.size)}")
                }
            }
            if (!view.showSummary) view.state.manifest?.let { Secondary("Last checked " + dates.checked(it.checked)) }
        }
    }
}

@Composable
internal fun DownloadSummary(
    view: DownloadDisplay, dates: DownloadDates, wide: Boolean, download: () -> Unit,
    stop: () -> Unit, onContinue: () -> Unit,
) {
    val state = view.state
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                state.progress != null -> TransferSummary(state.progress, state.stopping, stop)
                state.busy && !view.checking -> {
                    Text(view.subtitle, style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                wide -> Row(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SummaryHeading(view)
                        state.manifest?.let { Secondary("Last checked " + dates.checked(it.checked)) }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        view.summaryDates?.let { CycleDates(it, dates) }
                        SummaryActions(view, download, onContinue)
                    }
                }
                else -> {
                    SummaryHeading(view)
                    view.summaryDates?.let { CycleDates(it, dates) }
                    SummaryActions(view, download, onContinue)
                    state.manifest?.let { Secondary("Last checked " + dates.checked(it.checked)) }
                }
            }
        }
    }
}

@Composable
private fun SummaryHeading(view: DownloadDisplay) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (view.upToDate) Check()
        Text(view.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
    if (view.repairing) {
        val item = view.files.singleOrNull()
        Secondary(if (item != null) "The ${item.type.title} database couldn’t be opened. Download it again."
            else "Some databases couldn’t be opened. Download them again.")
    } else if (view.needsSetup) {
        Secondary("FlightIntel needs these databases for offline lookups. " +
            "Download charts, supplement pages and books separately.")
    } else if (view.inventory.expiredInUse && view.files.isNotEmpty() && view.focus?.status != EditionStatus.EXPIRED) {
        Text("Some installed data has expired.", color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun SummaryActions(view: DownloadDisplay, download: () -> Unit, onContinue: () -> Unit) {
    if (view.files.isNotEmpty()) {
        val size = formatBytes(view.files.sumOf { it.size })
        Text(databaseCount(view.files.size) + " · $size", style = MaterialTheme.typography.titleMedium)
        Button(
            onClick = download, modifier = Modifier.fillMaxWidth(),
            enabled = !view.offline && !view.state.busy,
            colors = if (view.focus?.offer == null) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
        ) {
            Icon(painterResource(R.drawable.ic_outline_download_24), null, Modifier.size(20.dp))
            val label = when {
                view.retry == view.files -> view.retryLabel
                view.repairing -> "Download again"
                view.files.size == 1 -> "Download database"
                else -> "Download all"
            }
            Text(label, Modifier.padding(start = 8.dp))
        }
    } else if (view.inventory.missing.isNotEmpty() && !view.checking && !view.offline && view.checked) {
        Secondary("Unavailable for this cycle · " + view.inventory.missing.joinToString { it.title })
    }
    if (view.canContinue) {
        if (view.files.isEmpty()) Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
        else TextButton(onClick = onContinue, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
    }
}

@Composable
private fun TransferSummary(progress: DownloadProgress, stopping: Boolean, stop: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val label = when {
            stopping -> "Stopping…"
            progress.installing -> "Installing"
            else -> "Downloading"
        }
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Text((progress.fraction * 100).toInt().toString() + "%", style = MaterialTheme.typography.titleMedium)
    }
    LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
    Text(formatBytes(progress.transferred) + " of " + formatBytes(progress.total))
    if (progress.files.size > 1) Secondary(progress.active.type.title)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (progress.files.size == 1) progress.active.type.title
            else "${progress.index} of ${databaseCount(progress.files.size)} installed",
            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = stop, enabled = !stopping) {
            Icon(painterResource(R.drawable.ic_outline_stop_circle_24), null, Modifier.size(20.dp))
            Text("Stop", Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
internal fun AvailableFiles(
    view: DownloadDisplay, dates: DownloadDates, download: (List<DatabaseFile>) -> Unit, splitFiles: Boolean = false,
) {
    if (view.files.isEmpty() || view.focusedOnly) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupHeading(if (view.needsSetup) "Available data" else "Available updates")
        for ([cycle, files] in view.available) {
            DatabaseCards(
                files, splitFiles,
                header = if (view.available.size == 1) null else {
                    {
                        Column(Modifier.padding(16.dp)) { CycleDates(cycle, dates) }
                        HorizontalDivider()
                    }
                },
            ) { file ->
                AvailableRow(file, view, dates) { download(listOf(file)) }
            }
        }
    }
}

@Composable
private fun AvailableRow(file: DatabaseFile, view: DownloadDisplay, dates: DownloadDates, download: () -> Unit) {
    val progress = view.state.progress
    val active = progress?.takeIf { it.active.id == file.id }
    val individual = view.showIndividualDownload(file)
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        contentPadding = PaddingValues(start = 16.dp, end = if (individual) 4.dp else 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        supportingContent = {
            Column(Modifier.fillMaxWidth().padding(top = 3.dp)) {
                when {
                    active == null -> DatabaseDetails(file.type)
                    active.installing -> {
                        Secondary("Installing…")
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    else -> {
                        Secondary(formatBytes(active.bytes) + " of " + formatBytes(file.size))
                        LinearProgressIndicator(
                            progress = { active.bytes.toFloat() / file.size },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        )
                    }
                }
            }
        },
        trailingContent = if (!individual) null else {
            {
                val label = "Download ${file.type.title}, effective ${dates.at(file.cycle.start)}"
                TooltipIconButton(
                    R.drawable.ic_outline_download_24, label,
                    enabled = !view.offline && !view.state.busy, onClick = download,
                )
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(file.type.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            when {
                progress == null -> Secondary(formatBytes(file.size))
                progress.files.indexOfFirst { it.id == file.id } in 0..<progress.index -> Check()
                active == null -> Secondary("Waiting")
            }
        }
    }
}

@Composable
internal fun InstalledFiles(
    view: DownloadDisplay, dates: DownloadDates, expansions: Map<String, Boolean>, toggle: (String, Boolean) -> Unit,
    splitFiles: Boolean = false,
) {
    if (view.installed.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupHeading("Installed data")
        for (group in view.installed) {
            key(group.status, group.cycle) {
                val current = group.status == EditionStatus.CURRENT
                val simple = current && view.files.isEmpty() && group.cycle == view.summaryCycle
                val expand = group.damaged > 0 ||
                    view.files.isEmpty() && (current || view.inventory.expiredInUse && group.status == EditionStatus.EXPIRED)
                val id = "${group.status}:${group.cycle.start}/${group.cycle.end}"
                val expanded = expansions[id] ?: expand
                DatabaseCards(
                    group.files, splitFiles, expanded = simple || expanded,
                    header = if (simple) null else {
                        {
                            EditionHeader(group, dates, expanded, group.cycle != view.summaryCycle || view.transferring) {
                                toggle(id, !expanded)
                            }
                            if (expanded) RowDivider()
                        }
                    },
                ) { file -> InstalledRow(file, current, dates) }
            }
        }
    }
}

@Composable
private fun DatabaseCards(
    files: List<DatabaseFile>, split: Boolean, expanded: Boolean = true,
    header: (@Composable () -> Unit)? = null, content: @Composable (DatabaseFile) -> Unit,
) {
    // Keep a single set of dates and a single expand action for each edition.
    val columns = if (split && header == null) databaseColumns(files) else emptyList()
    if (columns.isNotEmpty()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ScreenPadding)) {
            for ([title, group] in columns) {
                Card(Modifier.weight(1f), colors = facilityCardColors()) {
                    Text(
                        title, Modifier.padding(start = ScreenPadding, top = 12.dp).semantics { heading() },
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    )
                    DatabaseRows(group, content)
                }
            }
        }
    } else {
        Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
            header?.invoke()
            if (expanded) DatabaseRows(files, content)
        }
    }
}

@Composable
private fun DatabaseRows(files: List<DatabaseFile>, content: @Composable (DatabaseFile) -> Unit) {
    for ([index, file] in files.withIndex()) {
        if (index > 0) RowDivider()
        key(file.id) { content(file) }
    }
}

@Composable
private fun EditionHeader(
    group: InstalledGroup, dates: DownloadDates, expanded: Boolean, showDates: Boolean, toggle: () -> Unit,
) {
    ListItem(
        onClick = toggle,
        modifier = Modifier.semantics {
            role = Role.Button
            stateDescription = if (expanded) "Expanded" else "Collapsed"
        },
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent, supportingContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        contentPadding = PaddingValues(16.dp),
        supportingContent = if (!showDates) null else {
            { Column(Modifier.padding(top = 6.dp)) { CycleDates(group.cycle, dates) } }
        },
    ) {
        // The dates below need the full row width, including the space beneath the chevron.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusLabel(group.status)
            Text(group.countLabel, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Icon(
                painterResource(R.drawable.ic_outline_expand_more_24), null,
                Modifier.rotate(if (expanded) 180f else 0f),
            )
        }
    }
}

@Composable
private fun InstalledRow(file: DatabaseFile, current: Boolean, dates: DownloadDates) {
    ListItem(
        modifier = Modifier.heightIn(min = 48.dp),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        supportingContent = {
            Column(Modifier.padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DatabaseDetails(file.type)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    val style = MaterialTheme.typography.bodySmall
                    file.installedBytes?.let { Text("${formatBytes(it)} on device", style = style) }
                    if (file.readable) file.installedAt?.let { Text(dates.installed(it), style = style) }
                }
            }
        },
        trailingContent = if (file.readable && current) { { Check() } } else null,
    ) {
        FlowRow(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(file.type.title, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleMedium)
            if (!file.readable) StatusLabel(EditionStatus.DAMAGED)
        }
    }
}

internal fun databaseDetails(type: DatabaseType, airport: String? = null, replacement: Boolean = false) =
    buildAnnotatedString {
        if (replacement) append("Replacement · ")
        if (type.indexOnly) {
            if (!airport.isNullOrBlank()) append("$airport · ")
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("Index only. ") }
        }
        if (type == DatabaseType.OBSTACLES && !airport.isNullOrBlank()) append("Obstacles near $airport")
        else append(type.detail)
    }

@Composable
private fun DatabaseDetails(type: DatabaseType, airport: String? = null, replacement: Boolean = false) {
    Text(
        databaseDetails(type, airport, replacement),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun CycleDates(cycle: DataCycle, dates: DownloadDates) {
    val rows = listOf(
        "Effective" to dates.at(cycle.start),
        (if (dates.now >= cycle.end) "Expired" else "Expires") to dates.at(cycle.end),
    )
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyMedium
    val gap = with(LocalDensity.current) { 12.dp.roundToPx() }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = rows.any { [label, value] ->
            measurer.measure(label, style).size.width + measurer.measure(value, style).size.width + gap > constraints.maxWidth
        }
        Column(verticalArrangement = Arrangement.spacedBy(if (stacked) 6.dp else 2.dp)) {
            for ([label, value] in rows) {
                if (stacked) {
                    Column {
                        Secondary(label)
                        Text(value, style = style)
                    }
                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Secondary(label)
                    Text(value, style = style)
                }
            }
            dates.countdown(cycle)?.let {
                DownloadBadge(it, if (dates.now < cycle.start) MaterialTheme.colorScheme.onSurfaceVariant else staleColor())
            }
        }
    }
}

@Composable
private fun StatusLabel(status: EditionStatus) {
    val tint = when (status) {
        EditionStatus.CURRENT -> currentTint()
        EditionStatus.UPCOMING -> MaterialTheme.colorScheme.onSurfaceVariant
        EditionStatus.EXPIRED, EditionStatus.DAMAGED -> MaterialTheme.colorScheme.error
    }
    DownloadBadge(status.label, tint)
}

@Composable
private fun DownloadBadge(label: String, tint: Color) {
    TextBadge(label, tint.copy(alpha = 0.12f), tint, verticalInset = 3.dp)
}

@Composable
private fun GroupHeading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Secondary(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun currentTint() = if (isSystemInDarkTheme()) Color(0xFF81C995) else Color(0xFF216E39)

@Composable
private fun Check() {
    Icon(painterResource(R.drawable.ic_outline_check_circle_24), "Installed", Modifier.size(20.dp), tint = currentTint())
}

@Composable
private fun RowDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}
