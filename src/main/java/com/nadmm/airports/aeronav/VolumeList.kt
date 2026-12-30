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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.data.DownloadDates
import com.nadmm.airports.data.formatBytes
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkNote
import com.nadmm.airports.ui.facilityCardColors

@Composable
internal fun VolumeList(
    catalog: ChartCatalog, state: ChartsState, dates: DownloadDates, network: DownloadNetwork,
    grid: LazyGridState, selected: ChartSelection.Airport?, downloads: () -> Unit, settings: () -> Unit,
    retry: () -> Unit, choose: (code: String, delete: Boolean) -> Unit,
) {
    val validity = catalog.cycle.validity(dates.now)
    val expired = validity == ProcedureValidity.EXPIRED
    val density = LocalDensity.current
    val inlineWidth = with(density) { MaterialTheme.typography.bodyMedium.fontSize.toDp() * 22 }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = booleanResource(R.bool.facility_wide_layout) && maxWidth >= 600.dp * density.fontScale.coerceAtLeast(1f)
        val cardWidth = if (wide) (maxWidth - 44.dp) / 2 else maxWidth - 32.dp
        val stacked = cardWidth < inlineWidth
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (wide) 2 else 1), state = grid,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "summary", span = { GridItemSpan(maxLineSpan) }) {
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
                    Row(
                        Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Volumes", style = MaterialTheme.typography.titleMedium)
                        if (state.saved.size == catalog.volumes.size) {
                            val complete = catalog.volumes.count { state.saved[it.code]?.count == it.total }
                            Text(
                                "$complete of ${catalog.volumes.size} downloaded", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(catalog.volumes, key = { it.code }) { volume ->
                VolumeCard(
                    volume, state, volume.code == catalog.home, selected?.takeIf { it.volume == volume.code }?.identifier,
                    stacked, network == DownloadNetwork.OK && !expired, choose,
                )
            }
        }
    }
}

@Composable
private fun VolumeCard(
    volume: ChartVolume, state: ChartsState, home: Boolean, airport: String?, stacked: Boolean,
    canDownload: Boolean, choose: (String, Boolean) -> Unit,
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
            Text(volume.title, style = MaterialTheme.typography.titleMedium)
            if (home) Surface(color = colors.surfaceVariant, shape = MaterialTheme.shapes.small) {
                Text("Home", Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall)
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
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (airport != null) Text(airport, style = MaterialTheme.typography.labelLarge, color = colors.primary)
            Text(status, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            if (!deleting && usage != null && usage.count > 0) {
                Text(formatBytes(usage.bytes), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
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
    Card(
        colors = facilityCardColors(), border = if (airport != null) BorderStroke(2.dp, colors.primary) else null,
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
        IconButton(onClick = { expanded = true }, enabled = enabled) {
            Icon(painterResource(R.drawable.ic_outline_more_vert_24), "More options for $code")
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Delete downloaded charts", color = MaterialTheme.colorScheme.error) },
                onClick = { expanded = false; delete() },
            )
        }
    }
}
