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

package com.nadmm.airports.datis

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.FragmentColumn
import com.nadmm.airports.utils.TimeUtils

@Composable
internal fun DatisScreen(
    state: DatisState,
    localTime: Boolean,
    onRefresh: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
) {
    val context = LocalContext.current
    val feed = state.feed
    PullToRefreshBox(
        isRefreshing = state.loading && feed != null,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        FragmentColumn {
            when {
                feed == null && state.loading ->
                    CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
                feed == null || feed.reports.isEmpty() -> {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(if (state.failed) "Couldn’t load D-ATIS." else "No D-ATIS reports available.")
                        Button(onClick = onRefresh, enabled = !state.loading) {
                            Text(if (state.failed) "Try again" else "Refresh")
                        }
                    }
                }
                else -> {
                    if (state.failed) RefreshWarning(onRefresh, state.loading)
                    for (report in feed.reports) {
                        val issued = report.issued?.toEpochMilli()?.let {
                            if (localTime) TimeUtils.formatDateTimeLocal(context, it)
                            else TimeUtils.formatDateTimeUTC(context, it)
                        }
                        ReportCard(report, issued, onCopy, onShare)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportCard(
    report: Datis,
    issued: String?,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
) {
    val title = stringResource(when (report.type) {
        DatisType.Combined -> R.string.combined_atis
        DatisType.Arrival -> R.string.arrival_atis
        DatisType.Departure -> R.string.departure_atis
    })
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (report.code.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        report.code,
                        modifier = Modifier.defaultMinSize(minWidth = 52.dp).padding(10.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                if (report.phonetic.isNotBlank()) {
                    Text(
                        "Information ${report.phonetic}",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    issued?.let { "Issued $it" } ?: "Issue time unavailable",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row {
                IconButton(onClick = { onCopy(report.text) }) {
                    Icon(painterResource(R.drawable.ic_outline_content_copy_24), contentDescription = "Copy $title")
                }
                IconButton(onClick = { onShare(report.text) }) {
                    Icon(painterResource(R.drawable.ic_outline_share_24), contentDescription = "Share $title")
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        SelectionContainer {
            Text(report.text, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun RefreshWarning(onRetry: () -> Unit, loading: Boolean) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Couldn’t refresh. Showing earlier reports.",
                Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = onRetry, enabled = !loading,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer),
            ) { Text("Retry") }
        }
    }
}
