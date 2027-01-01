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

package com.nadmm.airports.wx.windsaloft

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.FlightIntelPullToRefreshBox
import com.nadmm.airports.ui.ScreenColumn
import com.nadmm.airports.ui.ScreenPadding
import com.nadmm.airports.ui.screenLayout
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.RetryMessage
import com.nadmm.airports.wx.WeatherStation
import com.nadmm.airports.wx.weatherCardColors
import java.time.ZoneId

@Composable
internal fun WindsAloftScreen(
    id: String, station: WeatherStation?, state: WindsAloftState, hour: Long, localTime: Boolean, refresh: () -> Unit,
) {
    val winds = state.report?.winds
    val warning = when {
        state.refreshing -> null
        state.stationUnavailable -> "Station information unavailable for $id."
        state.report?.status?.failure != null -> state.report.status.failure
        state.report?.status == ReportStatus.UNAVAILABLE ->
            if (winds == null) "No forecast available for $id." else "No new forecast available."
        else -> null
    }
    val scroll = key(winds != null) { rememberScrollState() }
    FlightIntelPullToRefreshBox(scroll, state.refreshing, refresh, hasContent = state.report != null) {
        if (winds == null) {
            ScreenColumn(scrollState = scroll) {
                WindsStation(id, station)
                if (warning != null) RetryMessage(warning, refresh)
                else if (state.report != null) Text("Loading winds aloft…")
                else CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
            }
            return@FlightIntelPullToRefreshBox
        }
        val zone = if (localTime) ZoneId.systemDefault() else ZoneId.of("UTC")
        val details = remember(winds, hour, zone) { WindsAloftDetails(winds, hour, zone) }
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = ScreenPadding)) {
            val size = MaterialTheme.typography.bodyMedium.fontSize
            val em = with(LocalDensity.current) { size.toDp() }
            // Allow for four wind readings, their symbols and the altitude at the user's text size.
            val wide = screenLayout.isWide && maxWidth >= em * 25 + 116.dp
            val compact = maxWidth < em * 17 + 44.dp
            Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                WindsStation(id, station)
                if (warning != null) RetryMessage("$warning Showing saved data from ${details.fetched}.", refresh)
                ForecastTable(id, details, wide, compact, scroll)
            }
        }
    }
}

@Composable
private fun WindsStation(id: String, station: WeatherStation?) {
    FlowRow(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            windsForecastTitle(id, station?.name), Modifier.alignByBaseline().padding(end = 12.dp),
            style = MaterialTheme.typography.titleSmall,
        )
        station?.elevation?.let { elevation ->
            Text(
                "Elevation $elevation", Modifier.alignByBaseline(),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ForecastTable(id: String, details: WindsAloftDetails, wide: Boolean, compact: Boolean, scroll: ScrollState) {
    var offset by rememberSaveable(id) { mutableIntStateOf(0) }
    var highlighted by rememberSaveable(id) { mutableIntStateOf(0) }
    val selected = details.selectedIndex(offset)
    val comparing = details.levels.firstOrNull { it.altitude == highlighted && it.hasValues }
    if (!wide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            details.periods.forEachIndexed { index, period ->
                FilterChip(
                    selected = selected == index, onClick = { offset = period.offset },
                    label = { Text(period.label, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                    enabled = period.available, modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 2.dp), horizontalArrangement = Arrangement.Center,
                )
            }
        }
    }
    Card(
        Modifier.fillMaxWidth().padding(top = if (wide) 12.dp else 4.dp, bottom = 8.dp),
        colors = weatherCardColors(),
    ) {
        ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")) {
            if (wide) WideHeading(details.periods)
            else PhoneHeading(details.periods[selected].timestamp, compact, comparing?.label)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.verticalScroll(scroll)) {
                for (level in details.levels) {
                    val active = comparing?.altitude == level.altitude
                    AltitudeRow(level, active, wide, compact, details.periods, selected) {
                        highlighted = if (active) 0 else level.altitude
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
                ForecastFooter(details.fetched)
            }
        }
    }
}

@Composable
private fun PhoneHeading(timestamp: String, compact: Boolean, comparing: String?) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                timestamp, Modifier.alignByBaseline().padding(end = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                comparing?.let { "Comparing $it" } ?: "Tap a row to compare",
                Modifier.alignByBaseline(), color = muted, style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
            val style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
            ProvideTextStyle(style.copy(color = muted)) {
                Text("Alt (MSL)", Modifier.weight(if (compact) 1.1f else 1f))
                Text("Wind (true)", Modifier.weight(if (compact) 1.35f else 1.1f), textAlign = TextAlign.End)
                if (!compact) Text("Speed", Modifier.weight(.85f), textAlign = TextAlign.End)
                Text("Temp", Modifier.weight(.85f), textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun WideHeading(periods: List<WindsPeriod>) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(.8f)) {
            Text("Alt (MSL)", style = MaterialTheme.typography.labelLarge)
            Text("Wind (true)", style = MaterialTheme.typography.bodySmall, color = muted)
        }
        for (period in periods) {
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { heading() },
                horizontalAlignment = Alignment.End,
            ) {
                Text(period.label, style = MaterialTheme.typography.titleSmall)
                Text(period.date, color = muted, style = MaterialTheme.typography.bodySmall)
                Text(period.time, color = muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun AltitudeRow(
    level: WindsLevel, active: Boolean, wide: Boolean, compact: Boolean,
    periods: List<WindsPeriod>, selected: Int, toggle: () -> Unit,
) {
    val requester = remember { BringIntoViewRequester() }
    val background = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    val readings = @Composable { modifier: Modifier ->
        Row(
            modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val altitudeWeight = when {
                wide -> .8f
                compact -> 1.1f
                else -> 1f
            }
            Text(level.label, Modifier.weight(altitudeWeight), fontWeight = FontWeight.Medium)
            if (wide) {
                level.readings.forEachIndexed { index, reading ->
                    // Screen readers traverse a whole row without repeating the column headers.
                    Column(
                        Modifier.weight(1f).semantics { text = AnnotatedString(periods[index].label) },
                        horizontalAlignment = Alignment.End,
                    ) {
                        WindValue(reading)
                        Text(reading.temperature, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                val reading = level.readings[selected]
                if (compact) {
                    Column(Modifier.weight(1.35f), horizontalAlignment = Alignment.End) {
                        WindValue(reading, directionOnly = reading.barb != null)
                        if (reading.barb != null) Text(reading.speed)
                    }
                } else if (reading.variable) {
                    WindValue(reading, Modifier.weight(1.95f))
                } else {
                    WindValue(reading, Modifier.weight(1.1f), directionOnly = true)
                    Text(reading.speed, Modifier.weight(.85f), textAlign = TextAlign.End)
                }
                Text(reading.temperature, Modifier.weight(.85f), textAlign = TextAlign.End)
            }
        }
    }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(requester).background(background)) {
        if (level.hasValues) {
            val action = when {
                wide -> if (active) "Clear highlight" else "Highlight altitude"
                active -> "Collapse comparison"
                else -> "Compare forecast times"
            }
            Surface(
                onClick = toggle,
                modifier = Modifier.semantics {
                    role = Role.Button
                    onClick(label = action, action = null)
                    stateDescription = if (wide) {
                        if (active) "Highlighted" else "Unselected"
                    } else if (active) "Expanded" else "Collapsed"
                },
                color = Color.Transparent,
            ) { readings(Modifier) }
        } else {
            readings(Modifier.semantics(mergeDescendants = true) {})
        }
        if (active && !wide) {
            Comparison(periods, level, selected, compact)
        }
        if (active) LaunchedEffect(requester, wide) { requester.bringIntoView() }
    }
}

@Composable
private fun Comparison(periods: List<WindsPeriod>, level: WindsLevel, selected: Int, compact: Boolean) {
    HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outline)
    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)) {
        periods.forEachIndexed { index, period ->
            val reading = level.readings[index]
            val line = Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {}
            val weight = if (selected == index) FontWeight.Bold else FontWeight.Medium
            val style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (compact) {
                Column(line) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(period.label, Modifier.alignByBaseline().padding(end = 6.dp), fontWeight = weight)
                        Text(period.timestamp, Modifier.alignByBaseline(), style = style)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        WindValue(reading, Modifier.weight(1f, fill = false))
                        Text(reading.temperature)
                    }
                }
            } else {
                Row(line, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1.5f)) {
                        Text(period.label, fontWeight = weight)
                        Text(period.timestamp, style = style)
                    }
                    WindValue(reading, Modifier.weight(1.45f))
                    Text(reading.temperature, Modifier.weight(.75f), textAlign = TextAlign.End)
                }
            }
        }
    }
}

@Composable
private fun ForecastFooter(fetched: String) {
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ProvideTextStyle(MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
            Text("Fetched $fetched")
            Text(stringResource(R.string.winds_aloft_source))
        }
    }
}
