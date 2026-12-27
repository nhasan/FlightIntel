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

package com.nadmm.airports.clocks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LongState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nadmm.airports.R

@Composable
internal fun StopwatchScreen(watch: Stopwatch, now: LongState, model: ClocksViewModel) {
    val scroll = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val wide = maxWidth >= 568.dp * scale
        val compact = maxHeight < 220.dp * scale
        val controls: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StopwatchFace(watch, now, compact)
                when {
                    watch.running -> TimerActions(
                        stringResource(R.string.pause), model::pauseStopwatch,
                        secondary = stringResource(R.string.leg),
                        onSecondary = {
                            model.markLeg()
                            // Anchor to the new first row on remeasure, after the split is inserted.
                            scroll.requestScrollToItem(0)
                        },
                    )
                    watch.active -> TimerActions(
                        stringResource(R.string.resume), model::startStopwatch,
                        secondary = stringResource(R.string.reset), onSecondary = model::resetStopwatch,
                    )
                    else -> TimerActions(stringResource(R.string.start), model::startStopwatch)
                }
            }
        }
        val legs: @Composable () -> Unit = {
            if (watch.splits.isEmpty()) {
                Text(
                    "Tap Leg to record a split without stopping.",
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column {
                    LegRow("Leg", "Duration", "Total", heading = true)
                    HorizontalDivider()
                    LazyColumn(state = scroll) {
                        items(watch.splits.size, key = { watch.splits.size - it }) { position ->
                            val index = watch.splits.lastIndex - position
                            LegRow(
                                (index + 1).toString(),
                                formatTimer(watch.legMillis(index)),
                                formatTimer(watch.splits[index]),
                            )
                        }
                    }
                }
            }
        }

        if (wide) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { controls() }
                Column(Modifier.weight(1f)) { legs() }
            }
        } else {
            // Leave the history reachable even with large text in a short split-screen window.
            val limit = if (watch.splits.isEmpty()) maxHeight else maxHeight * 0.68f
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 540.dp).fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.heightIn(max = limit).verticalScroll(rememberScrollState())) { controls() }
                Column(Modifier.weight(1f)) { legs() }
            }
        }
    }
}

@Composable
private fun StopwatchFace(watch: Stopwatch, now: LongState, compact: Boolean) {
    val elapsed = now.longValue
    ClockCard(Modifier.fillMaxWidth()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
            Text(
                when {
                    watch.running -> "Running"
                    watch.active -> "Paused"
                    else -> "Ready"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            watch.currentLegMillis(elapsed)?.let { current ->
                Text(
                    "Leg ${watch.splits.size + 1} · ${formatTimer(current)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ClockDigits(formatTimer(watch.elapsed(elapsed)), timer = true, compact = compact)
    }
}

@Composable
private fun LegRow(number: String, duration: String, total: String, heading: Boolean = false) {
    val typography = MaterialTheme.typography
    val style = if (heading) typography.labelLarge else typography.bodyLarge.copy(fontFeatureSettings = "tnum")
    val color = if (heading) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val size = remember(style) { TextAutoSize.StepBased(10.sp, style.fontSize, 1.sp) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = if (heading) 36.dp else 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(number, Modifier.weight(0.5f), autoSize = size, maxLines = 1, color = color, style = style)
        for (time in listOf(duration, total)) {
            Text(
                time, Modifier.weight(1f), autoSize = size, maxLines = 1,
                color = color, style = style, textAlign = TextAlign.End,
            )
        }
    }
}
