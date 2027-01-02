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

package com.nadmm.airports.aeronav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.data.DownloadDates
import com.nadmm.airports.ui.ActionMenu
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkNote
import com.nadmm.airports.ui.ExpandableHeader
import com.nadmm.airports.ui.MenuAction
import com.nadmm.airports.ui.TextBadge
import com.nadmm.airports.ui.TooltipIconButton
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.ui.screenContentPadding
import com.nadmm.airports.ui.screenLayout
import com.nadmm.airports.ui.sectionIndexWidth

@Composable
internal fun VolumeList(
    catalog: ChartCatalog, state: ChartsState, dates: DownloadDates, network: DownloadNetwork,
    list: LazyListState, regionIndex: LazyListState, selection: ChartSelection,
    downloads: () -> Unit, settings: () -> Unit, retry: () -> Unit,
    reveal: String?, revealed: () -> Unit, setExpanded: (ChartRegion, Boolean) -> Unit,
    choose: (code: String, delete: Boolean) -> Unit,
) {
    val validity = catalog.cycle.validity(dates.now)
    val expired = validity == ProcedureValidity.EXPIRED
    val density = LocalDensity.current
    val inlineWidth = with(density) { MaterialTheme.typography.bodyMedium.fontSize.toDp() * 22 }
    val summary = @Composable {
        Column {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                CycleDetails(catalog.cycle, dates, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            }
            if (validity != ProcedureValidity.CURRENT) CycleWarning(catalog.cycle, dates, downloads)
            if (!expired) DownloadNetworkNote(
                network, offline = "Offline. Saved charts are available in Instrument Procedures.",
                metered = "Turn on “Use mobile data” to download volumes on this network.",
                onSettings = settings, modifier = Modifier.padding(top = 8.dp),
            )
            if (state.unreadable.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Chart storage is unavailable.", Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = retry, enabled = !state.busy) { Text("Retry") }
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = screenLayout
        val indexWidth = layout.sectionIndexWidth(maxWidth)
        val showIndex = indexWidth > 0.dp
        val paneWidth = if (showIndex) maxWidth - indexWidth - 1.dp else maxWidth
        val wide = layout.fitsTwoColumns(paneWidth)
        val columns = if (wide) 2 else 1
        val cardWidth = if (wide) (paneWidth - 44.dp) / 2 else paneWidth - 32.dp
        val stacked = cardWidth < inlineWidth
        Row(Modifier.fillMaxSize()) {
            if (showIndex) {
                ChartRegionIndex(catalog, state, regionIndex, summary, Modifier.width(indexWidth)) { region ->
                    setExpanded(region, true)
                    list.requestScrollToItem(catalog.regionListIndex(region.code))
                }
                VerticalDivider()
            }
            LazyColumn(
                modifier = Modifier.weight(1f), state = list, contentPadding = screenContentPadding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "summary") {
                    if (!showIndex) summary()
                    VolumeSummary(catalog, state, showIndex)
                }
                items(catalog.regions, key = { "region:${it.code}" }) { region ->
                    val expanded = selection.expanded(region, showIndex)
                    RegionCard(region, expanded, state, columns, toggle = { setExpanded(region, !expanded) }) { volume ->
                        val airport = selection.airport?.takeIf { it.volume == volume.code }
                        VolumeRow(
                            volume, state, volume.code == catalog.home, airport?.identifier, stacked,
                            network == DownloadNetwork.OK && !expired, choose,
                            onRevealed = revealed.takeIf { reveal == volume.code },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VolumeSummary(catalog: ChartCatalog, state: ChartsState, showIndex: Boolean) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = if (showIndex) 0.dp else 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val count = catalog.regions.size
        Text(
            if (count == 1) "1 region" else "$count regions",
            Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleMedium,
        )
        catalog.volumes.completedCount(state.saved)?.let { complete ->
            Text(
                volumeCompletion(complete, catalog.volumes.size),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RegionCard(
    region: ChartRegion, expanded: Boolean, state: ChartsState, columns: Int, toggle: () -> Unit,
    content: @Composable (ChartVolume) -> Unit,
) {
    val requester = remember { BringIntoViewRequester() }
    var reveal by remember { mutableStateOf(false) }
    Card(Modifier.bringIntoViewRequester(requester), colors = facilityCardColors()) {
        RegionHeader(region, expanded, state) {
            reveal = !expanded
            toggle()
        }
        if (expanded) {
            HorizontalDivider()
            FlowRow(
                Modifier.fillMaxWidth(), maxItemsInEachRow = columns, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                region.volumes.forEachIndexed { index, volume ->
                    key(volume.code) {
                        Column(Modifier.weight(1f)) {
                            if (index >= columns) HorizontalDivider()
                            content(volume)
                        }
                    }
                }
                if (region.volumes.size % columns != 0) Spacer(Modifier.weight(1f))
            }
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
private fun RegionHeader(region: ChartRegion, expanded: Boolean, state: ChartsState, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val count = region.volumes.size
    ExpandableHeader(
        expanded, toggle, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column {
            FlowRow(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(region.name, Modifier.padding(end = 8.dp), style = type.titleMedium)
                Text(
                    if (count == 1) "1 volume" else "$count volumes",
                    style = type.bodyMedium, color = colors.onSurfaceVariant,
                )
            }
            if (!expanded) {
                val saved = region.usage(state.saved)
                if (saved != null && saved.count > 0) {
                    Text(
                        "${chartCount(saved.count)} saved · ${storageUsed(saved.bytes)}",
                        style = type.bodySmall, color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun storageUsed(bytes: Long) = chartStorageUsed(bytes, LocalLocale.current.platformLocale)

@Composable
private fun VolumeRow(
    volume: ChartVolume, state: ChartsState, home: Boolean, airport: String?, stacked: Boolean,
    canDownload: Boolean, choose: (String, Boolean) -> Unit, onRevealed: (() -> Unit)?,
) {
    val code = volume.code
    val usage = state.saved[code]
    val complete = usage?.count == volume.total
    val active = state.progress?.code == code
    val deleting = state.deleting == code
    val colors = MaterialTheme.colorScheme
    val heading = @Composable {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(code, style = MaterialTheme.typography.titleSmall)
            if (airport != null) Text(airport, style = MaterialTheme.typography.labelLarge, color = colors.primary)
            if (home) {
                TextBadge(
                    "Home", colors.surfaceVariant, colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall, horizontalInset = 2.dp,
                )
            }
        }
    }
    val details = @Composable {
        val status = when {
            deleting -> "Deleting charts…"
            code in state.unreadable -> "Storage unavailable"
            usage == null -> "Checking saved charts…"
            complete -> "All ${chartCount(volume.total)} downloaded"
            active || usage.count > 0 -> "${usage.count} of ${volume.total} downloaded"
            else -> chartCount(volume.total)
        }
        Column {
            Text(status, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            if (!deleting && usage != null && usage.count > 0) {
                Text(storageUsed(usage.bytes), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
    val actions = @Composable {
        if (usage != null && !active && !deleting) Row(verticalAlignment = Alignment.CenterVertically) {
            if (complete) {
                Icon(
                    painterResource(R.drawable.ic_outline_check_circle_24), null,
                    Modifier.size(24.dp), tint = colors.primary,
                )
            } else {
                val action = when {
                    code in state.retry -> "Retry"
                    usage.count > 0 -> "Resume"
                    else -> "Download"
                }
                FilledTonalButton(
                    onClick = { choose(code, false) }, enabled = canDownload && !state.busy,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(action, Modifier.clearAndSetSemantics { contentDescription = "$action $code" })
                }
            }
            if (usage.count > 0) VolumeMenu(code, !state.busy) { choose(code, true) }
        }
    }
    val reveal = if (airport != null) {
        val requester = remember { BringIntoViewRequester() }
        LaunchedEffect(airport) {
            // Consume the lookup before scrolling so an interrupted scroll does not replay.
            if (onRevealed != null) {
                onRevealed()
                requester.bringIntoView()
            }
        }
        Modifier.bringIntoViewRequester(requester)
    } else Modifier
    Surface(
        modifier = reveal,
        color = if (airport != null) colors.primaryContainer else Color.Transparent,
        contentColor = colors.onSurface,
    ) {
        val padding = Modifier.fillMaxWidth().padding(
            start = 16.dp, end = if (usage != null && usage.count > 0) 4.dp else 12.dp, top = 10.dp, bottom = 10.dp,
        )
        if (stacked) {
            Column(padding) {
                heading()
                FlowRow(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    details()
                    actions()
                }
            }
        } else {
            Row(padding, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    heading()
                    details()
                }
                actions()
            }
        }
    }
}

@Composable
private fun VolumeMenu(code: String, enabled: Boolean, delete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TooltipIconButton(R.drawable.ic_outline_more_vert_24, "More options for $code", enabled = enabled) {
            expanded = true
        }
        ActionMenu(expanded, { expanded = false }) {
            listOf(MenuAction("Delete downloaded charts", destructive = true, onClick = delete))
        }
    }
}
