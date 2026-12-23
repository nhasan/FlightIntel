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

package com.nadmm.airports.wx.taf

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.FragmentColumn
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.wx.FlightCategoryBadge
import com.nadmm.airports.wx.Measurement
import com.nadmm.airports.wx.RawReport
import com.nadmm.airports.wx.ReportCard
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.RetryMessage
import com.nadmm.airports.wx.flightCategoryTint
import com.nadmm.airports.wx.staleColor
import com.nadmm.airports.wx.utils.ReportField
import com.nadmm.airports.wx.utils.observationAge
import kotlinx.coroutines.delay
import java.time.ZoneId
import kotlin.math.roundToInt

@Composable
internal fun TafScreen(
    state: TafState, localTime: Boolean, refresh: () -> Unit,
    header: @Composable (TafStation) -> Unit, hideToolbar: () -> Unit,
    copy: (String) -> Unit, share: (String) -> Unit,
) {
    val station = state.station
    val report = state.report
    val taf = report?.taf
    val scroll = rememberScrollState()
    val positions = remember(taf) { ForecastPositions() }
    PullToRefreshBox(
        isRefreshing = state.refreshing && taf != null, onRefresh = refresh, modifier = Modifier.fillMaxSize(),
    ) {
        FragmentColumn(scrollState = scroll) {
            // Include the issuer's full header height in jumps from the timeline.
            if (station != null) {
                Box(Modifier.onPlaced { positions.origin = it }) { header(station) }
            }
            if (station == null || taf == null) {
                when {
                    state.stationError != null -> RetryMessage(state.stationError, refresh)
                    state.refreshing || station == null || report == null ->
                        CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
                    report.status == ReportStatus.FAILED -> RetryMessage("Couldn’t fetch the TAF for ${station.id}.", refresh)
                    else -> RetryMessage("No TAF available for ${station.id}.", refresh)
                }
                return@FragmentColumn
            }
            if (report.saved && !state.refreshing) {
                val reason = if (report.status == ReportStatus.FAILED) "Refresh failed." else "No newer TAF available."
                RetryMessage("$reason Showing a saved TAF.", refresh)
            }
            val zone = if (localTime) ZoneId.systemDefault() else ZoneId.of("UTC")
            val details = remember(taf, station, zone) { TafDetails(taf, zone, station.declination) }
            ForecastBody(details, scroll, positions, hideToolbar, copy, share)
            details.remarks?.let { ReportCard { Text(it, style = MaterialTheme.typography.bodyMedium) } }
            details.fetched?.let {
                Text(
                    "Fetched $it", Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Card heights vary with the text scale, sky layers, and the width of the two-column layout. */
private class ForecastPositions {
    lateinit var origin: LayoutCoordinates
    val cards = mutableMapOf<String, LayoutCoordinates>()
}

@Composable
private fun ForecastBody(
    details: TafDetails, scroll: ScrollState, positions: ForecastPositions, hideToolbar: () -> Unit,
    copy: (String) -> Unit, share: (String) -> Unit,
) {
    val taf = details.taf
    val now = liveTimeMillis()
    val wide = booleanResource(R.bool.facility_wide_layout)
    var raw by rememberSaveable(taf.stationId) { mutableStateOf(false) }
    var earlier by rememberSaveable(taf.stationId, taf.issueTime) { mutableStateOf(false) }
    var selected by remember(details) { mutableStateOf<String?>(null) }

    LaunchedEffect(selected) {
        val target = selected ?: return@LaunchedEffect
        // A tap on a past period first opens Earlier periods. Wait for its new position.
        withFrameNanos { }
        try {
            val card = positions.cards[target]?.takeIf { it.isAttached } ?: return@LaunchedEffect
            val y = positions.origin.localPositionOf(card, Offset.Zero).y
            scroll.animateScrollTo(y.roundToInt())
            delay(1200)
        } finally {
            if (selected == target) selected = null
        }
    }

    val timeline: @Composable () -> Unit = {
        if (details.periods.isNotEmpty()) {
            TafTimeline(details, now) { period ->
                // Programmatic scrolling bypasses the toolbar's nested-scroll behavior.
                hideToolbar()
                if (period.to <= now) earlier = true
                selected = period.id
            }
        }
    }
    val summary: @Composable () -> Unit = {
        ForecastSummary(details, now)
        if (!wide) timeline()
        RawReport("TAF", taf.rawText.orEmpty(), raw, { raw = !raw }, copy, share, details.text.formatted)
    }
    val periods: @Composable () -> Unit = {
        val [past, remaining] = details.periods.partition { it.to <= now }
        if (past.isNotEmpty()) EarlierPeriods(past.size, earlier) { earlier = !earlier }
        for (period in if (earlier) past + remaining else remaining) {
            key(period.id) {
                ForecastCard(
                    details, period, now, selected == period.id,
                    Modifier.onPlaced { positions.cards[period.id] = it },
                )
            }
        }
    }

    val spacing = Arrangement.spacedBy(10.dp)
    Column(Modifier.fillMaxWidth(), verticalArrangement = spacing) {
        if (wide && details.periods.isNotEmpty()) {
            timeline()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = spacing) { summary() }
                Column(Modifier.weight(1f), verticalArrangement = spacing) { periods() }
            }
        } else {
            summary()
            periods()
        }
    }
}

@Composable
private fun ForecastSummary(details: TafDetails, now: Long) {
    val taf = details.taf
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    ReportCard {
        FlowRow(
            Modifier.fillMaxWidth().semantics { heading() },
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Issued ${details.issued}", Modifier.alignByBaseline().padding(end = 8.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                observationAge(taf.issueTime, now), Modifier.alignByBaseline(),
                color = muted, style = MaterialTheme.typography.bodyMedium,
            )
        }
        val status = when {
            taf.cancelled -> "Forecast cancelled or unavailable"
            now >= taf.validTimeTo -> "Expired"
            else -> null
        }
        if (status != null || details.text.revision != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                details.text.revision?.let {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(it, Modifier.padding(horizontal = 10.dp, vertical = 3.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }
                status?.let { Text(it, color = staleColor(), style = MaterialTheme.typography.labelLarge) }
            }
        }
        details.validity?.let {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Measurement(ReportField("Valid", it), muted)
            details.countdown(now)?.let { countdown -> Measurement(countdown, muted) }
        }
    }
}

@Composable
private fun EarlierPeriods(count: Int, expanded: Boolean, toggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(
            role = Role.Button, onClickLabel = if (expanded) "Collapse" else "Expand", onClick = toggle,
        ).padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Earlier periods ($count)", style = MaterialTheme.typography.titleSmall)
        Icon(painterResource(R.drawable.ic_outline_expand_more_24), null, Modifier.rotate(if (expanded) 180f else 0f))
    }
}

@Composable
private fun ForecastCard(
    details: TafDetails, period: TafPeriod, now: Long, selected: Boolean, modifier: Modifier,
) {
    val current = period.contains(now)
    val timing = period.timing(now)
    val timingIndex = if (current) period.groups.lastIndex else 0
    val tint = flightCategoryTint(period.category.name)
    val colors = MaterialTheme.colorScheme
    val outline = when {
        selected -> Modifier.border(2.dp, tint, MaterialTheme.shapes.medium)
        current && !period.conditional -> Modifier.border(1.dp, tint.copy(alpha = 0.55f), MaterialTheme.shapes.medium)
        else -> Modifier
    }
    ReportCard(modifier.padding(start = if (period.conditional) 14.dp else 0.dp).then(outline)) {
        for ([i, group] in period.groups.withIndex()) {
            val groupTint = flightCategoryTint(group.category.name)
            if (i > 0) HorizontalDivider(color = colors.outlineVariant)
            FlowRow(
                Modifier.fillMaxWidth().semantics { heading() },
                horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    Modifier.align(Alignment.CenterVertically).padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FlightCategoryBadge(group.category)
                    Text(group.label, style = MaterialTheme.typography.titleMedium)
                }
                if (timing != null && i == timingIndex) {
                    Text(
                        timing, Modifier.align(Alignment.CenterVertically),
                        color = if (current) groupTint else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (current) FontWeight.Bold else null,
                    )
                }
            }
            if (i == 0) {
                Text(
                    details.range(period.from, period.to),
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                )
                HorizontalDivider(color = colors.outlineVariant)
            }
            group.becoming?.let {
                Measurement(ReportField("Becoming by", "${details.time(it)} ${details.timeZone(it)}"), groupTint)
            }
            for (field in details.fields[group.index]) Measurement(field, groupTint)
        }
    }
}
