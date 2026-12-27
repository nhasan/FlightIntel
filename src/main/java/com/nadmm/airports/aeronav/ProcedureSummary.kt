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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.data.DownloadDates

@Composable
internal fun ProcedureSummary(
    catalog: ProcedureCatalog, dates: DownloadDates, wide: Boolean, state: ProcedureState,
    offline: Boolean, download: () -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        if (wide) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(32.dp),
            ) {
                CycleDetails(catalog.cycle, dates, Modifier.weight(1f), catalog.volume)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    SavedCharts(state, offline, download)
                }
            }
        } else {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CycleDetails(catalog.cycle, dates, volume = catalog.volume)
                SavedCharts(state, offline, download)
            }
        }
    }
}

@Composable
internal fun CycleDetails(
    cycle: ProcedureCycle, dates: DownloadDates, modifier: Modifier = Modifier, volume: String? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Cycle ${cycle.code}", style = MaterialTheme.typography.titleMedium)
            if (volume != null) Text("Volume $volume", style = MaterialTheme.typography.titleMedium)
        }
        CycleDate("Effective", dates.at(cycle.starts))
        CycleDate("Expires", dates.at(cycle.expires))
    }
}

@Composable
private fun CycleDate(label: String, date: String) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(date, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SavedCharts(state: ProcedureState, offline: Boolean, download: () -> Unit) {
    if (state.storageUnavailable) return
    val files = state.downloads
    val saved = files.saved.size
    FlowRow(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when {
                state.deleting -> "Deleting charts…"
                state.missing == 0 -> "All charts downloaded"
                else -> "$saved of ${saved + state.missing} downloaded"
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        if (!state.busy && state.missing > 0 && !offline) {
            val retry = files.retryBatch
            FilledTonalButton(onClick = download) {
                Icon(
                    painterResource(if (retry) R.drawable.ic_outline_refresh_24 else R.drawable.ic_outline_download_24),
                    null, Modifier.size(18.dp),
                )
                Text(if (retry) "Retry" else "Download all", Modifier.padding(start = 6.dp))
            }
        }
    }
}

@Composable
internal fun DownloadProgress(
    done: Int, total: Int, stopping: Boolean, stop: () -> Unit, title: String? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                when {
                    stopping -> "Stopping after this chart…"
                    total == 0 -> "Checking saved charts…"
                    else -> "Downloading ${(done + 1).coerceAtMost(total)} of $total"
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            if (total == 0) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress = { done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
        }
        TextButton(onClick = stop, enabled = !stopping) { Text("Stop") }
    }
}

@Composable
internal fun CycleWarning(cycle: ProcedureCycle, dates: DownloadDates, downloads: () -> Unit) {
    val expired = cycle.validity(dates.now) == ProcedureValidity.EXPIRED
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = MaterialTheme.shapes.medium,
        color = if (expired) colors.errorContainer else colors.tertiaryContainer,
        contentColor = if (expired) colors.onErrorContainer else colors.onTertiaryContainer,
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (expired) "Charts expired ${dates.at(cycle.expires)}"
                else "Charts take effect ${dates.at(cycle.starts)}",
                Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            )
            if (expired) TextButton(onClick = downloads) { Text("Downloads") }
        }
    }
}
