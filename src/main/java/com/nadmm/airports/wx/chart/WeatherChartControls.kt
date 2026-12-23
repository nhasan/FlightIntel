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

package com.nadmm.airports.wx.chart

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R

@Composable
internal fun ChartPeriods(
    close: (() -> Unit)? = null,
    alignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable RowScope.() -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (close != null) ExitFullScreenButton(close)
        Row(
            Modifier.fillMaxWidth().selectableGroup().scrollPeriods(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, alignment),
            content = content,
        )
    }
}

@Composable
private fun Modifier.scrollPeriods(): Modifier {
    val scroll = rememberScrollState()
    val boundary = remember(scroll) { ChartPeriodScroll { scroll.maxValue > 0 } }
    return nestedScroll(boundary).horizontalScroll(scroll)
}

/** Keep horizontal drags on a scrollable strip, including at its ends. Vertical motion belongs to the page. */
internal class ChartPeriodScroll(private val scrollable: () -> Boolean) : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        if (scrollable()) Offset(available.x, 0f) else Offset.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
        if (scrollable()) Velocity(available.x, 0f) else Velocity.Zero
}

@Composable
internal fun PeriodChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(selected, label) {
        if (selected) requester.bringIntoView()
    }
    FilterChip(
        selected = selected, onClick = onClick, label = { Text(label) },
        modifier = modifier.bringIntoViewRequester(requester),
        contentPadding = PaddingValues(horizontal = 4.dp),
    )
}

@Composable
internal fun <T : WeatherChart> ChartStepper(
    previous: T?, next: T?, previousLabel: String, nextLabel: String,
    select: (T) -> Unit, value: @Composable (Modifier) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val chevron = painterResource(R.drawable.ic_outline_expand_more_24)
        IconButton(onClick = { previous?.let(select) }, enabled = previous != null) {
            Icon(chevron, previousLabel, Modifier.rotate(90f))
        }
        value(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
        IconButton(onClick = { next?.let(select) }, enabled = next != null) {
            Icon(chevron, nextLabel, Modifier.rotate(-90f))
        }
    }
}
