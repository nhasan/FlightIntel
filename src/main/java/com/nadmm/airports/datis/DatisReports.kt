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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.Feedback
import com.nadmm.airports.ui.FlightIntelToggleChip
import com.nadmm.airports.ui.RefreshProgressBar
import com.nadmm.airports.ui.ReportActions
import com.nadmm.airports.ui.TooltipIconButton
import com.nadmm.airports.ui.copy
import com.nadmm.airports.ui.share
import com.nadmm.airports.utils.TimeUtils

/** Inline content. The airport page owns scrolling, expansion and pull-to-refresh. */
@Composable
internal fun DatisReports(
    code: String, state: DatisState, localTime: Boolean, wide: Boolean,
    rawReports: Set<DatisType>, feedback: Feedback, toggleRaw: (DatisType) -> Unit,
    airportRefreshing: Boolean, refresh: () -> Unit,
) {
    val context = LocalContext.current
    fun timestamp(time: Long) = if (localTime) TimeUtils.formatDateTimeLocal(context, time)
        else TimeUtils.formatDateTimeUTC(context, time)

    val feed = state.feed
    val status = when {
        feed != null -> {
            val label = if (state.failed) "Saved" else "Fetched"
            "$code · $label ${timestamp(feed.fetchedAt)}"
        }
        state.loading -> "Loading $code D-ATIS…"
        else -> "Couldn’t load D-ATIS for $code."
    }
    // A whole-airport refresh already has a progress bar above the list.
    val showProgress = state.loading && !airportRefreshing
    val initial = feed == null && !state.failed
    Box {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                status, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when {
                showProgress && initial -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                state.failed -> TextButton(onClick = refresh, enabled = !state.loading) { Text("Retry") }
                else -> TooltipIconButton(
                    R.drawable.ic_outline_refresh_24, "Refresh D-ATIS", enabled = !state.loading, onClick = refresh,
                )
            }
        }
        if (showProgress && !initial) RefreshProgressBar()
    }
    if (feed == null) return
    if (state.failed) {
        Text(
            "Couldn’t refresh D-ATIS.", Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
        )
    }
    val reports = feed.reports
    @Composable
    fun ReportContent(report: Datis) {
        val issued = report.issued?.let { timestamp(it.toEpochMilli()) }
        Report(report, issued, report.type in rawReports, feedback) { toggleRaw(report.type) }
    }
    when {
        reports.isEmpty() -> Text(
            "No D-ATIS reports available.", Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        wide && reports.size == 2 -> Box(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth()) {
                for (report in reports) {
                    Column(Modifier.weight(1f)) { ReportContent(report) }
                }
            }
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        else -> reports.forEachIndexed { index, report ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            ReportContent(report)
        }
    }
}

@Composable
private fun Report(report: Datis, issued: String?, showRaw: Boolean, feedback: Feedback, toggleRaw: () -> Unit) {
    val title = stringResource(when (report.type) {
        DatisType.Combined -> R.string.combined_atis
        DatisType.Arrival -> R.string.arrival_atis
        DatisType.Departure -> R.string.departure_atis
    })
    val issueTime = issued?.let { "Issued $it" } ?: "Issue time unavailable"
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp)) {
        val compact = maxWidth < 370.dp * LocalDensity.current.fontScale
        Column {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (report.code.isNotBlank()) {
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(
                            report.code, Modifier.defaultMinSize(minWidth = 48.dp).padding(8.dp),
                            textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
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
                    if (!compact) Text(issueTime, style = MaterialTheme.typography.bodySmall, color = secondary)
                }
                if (!compact) DatisActions(title, report.text, showRaw, feedback, toggleRaw)
            }
            if (compact) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(issueTime, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = secondary)
                    DatisActions(title, report.text, showRaw, feedback, toggleRaw)
                }
            }
        }
    }
    SelectionContainer {
        Text(
            if (showRaw) report.text else report.decodedText,
            Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun DatisActions(title: String, text: String, showRaw: Boolean, feedback: Feedback, toggleRaw: () -> Unit) {
    val type = stringResource(R.string.datis)
    Row(verticalAlignment = Alignment.CenterVertically) {
        FlightIntelToggleChip("Raw", showRaw, onClick = toggleRaw)
        ReportActions(
            "Copy $title", "Share $title",
            onCopy = { feedback.copy(type, text) }, onShare = { feedback.share(type, text) },
        )
    }
}
