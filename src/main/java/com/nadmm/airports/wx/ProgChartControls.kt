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

package com.nadmm.airports.wx

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import java.time.ZoneId

@Composable
internal fun ProgChartControls(
    chart: ProgChart, zone: ZoneId, select: (ProgChart) -> Unit, close: (() -> Unit)?,
) {
    val times = remember(chart.schedule, zone) { ProgChartTimes(chart.schedule, zone) }
    val selected = times.day(chart.index)
    val periods = times.periods(selected)
    val gap = Arrangement.spacedBy(6.dp)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
            if (close != null) ExitFullScreenButton(close)
            Row(Modifier.scrollPeriods(), horizontalArrangement = gap) {
                PeriodChip("Analysis", selected == null) { select(chart.copy(index = 0)) }
                for (date in times.days) {
                    PeriodChip(times.dateLabel(date), selected == date) {
                        if (selected != date) select(chart.copy(index = times.periods(date).first()))
                    }
                }
            }
        }
        if (periods.size > 1) {
            Row(
                Modifier.fillMaxWidth().selectableGroup().scrollPeriods(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            ) {
                for (index in periods) {
                    PeriodChip(times.timeLabel(index), chart.index == index) { select(chart.copy(index = index)) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val previous = chart.step(-1)
            val next = chart.step(1)
            val chevron = painterResource(R.drawable.ic_outline_expand_more_24)
            IconButton(onClick = { previous?.let(select) }, enabled = previous != null) {
                Icon(chevron, "Previous chart", Modifier.rotate(90f))
            }
            Text(
                times.validLabel(chart.index),
                Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleSmall.copy(lineBreak = LineBreak.Heading),
                textAlign = TextAlign.Center,
            )
            IconButton(onClick = { next?.let(select) }, enabled = next != null) {
                Icon(chevron, "Next chart", Modifier.rotate(-90f))
            }
        }
    }
}

@Composable
private fun Modifier.scrollPeriods(): Modifier {
    val scroll = rememberScrollState()
    val view = LocalView.current
    // Reserve drags that start on a scrollable strip before ViewPager2 claims the gesture.
    return pointerInput(view, scroll) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (scroll.maxValue > 0) {
                val parent = view.parent
                parent?.requestDisallowInterceptTouchEvent(true)
                try {
                    while (currentEvent.changes.any { it.pressed }) awaitPointerEvent()
                } finally {
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
        }
    }.horizontalScroll(scroll)
}

@Composable
private fun PeriodChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(selected, label) {
        if (selected) requester.bringIntoView()
    }
    FilterChip(
        selected = selected, onClick = onClick, label = { Text(label) },
        modifier = Modifier.bringIntoViewRequester(requester),
        contentPadding = PaddingValues(horizontal = 4.dp),
    )
}
