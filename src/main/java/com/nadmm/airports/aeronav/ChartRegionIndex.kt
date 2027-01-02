/*
 * FlightIntel for Pilots
 *
 * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.SectionIndexHeading
import com.nadmm.airports.ui.SectionIndexRow
import com.nadmm.airports.ui.screenContentPadding

// The summary is always item zero, including when the cycle details move to the side.
internal fun ChartCatalog.regionListIndex(code: String) = 1 + regions.indexOfFirst { it.code == code }

/** Don't present a partial scan as a completed count. */
internal fun List<ChartVolume>.completedCount(saved: Map<String, VolumeUsage>): Int? =
    count { volume -> (saved[volume.code] ?: return null).count == volume.total }

internal fun volumeCompletion(complete: Int, total: Int) = when {
    total != 1 -> "$complete of $total volumes complete"
    complete == 1 -> "1 volume complete"
    else -> "1 volume incomplete"
}

@Composable
internal fun ChartRegionIndex(
    catalog: ChartCatalog, state: ChartsState, list: LazyListState, summary: @Composable () -> Unit,
    modifier: Modifier, onJump: (ChartRegion) -> Unit,
) {
    LazyColumn(modifier, state = list, contentPadding = screenContentPadding(top = 8.dp)) {
        item("cycle") { summary() }
        item("heading") { SectionIndexHeading("Jump to region", "Complete") }
        items(catalog.regions, key = { "region:${it.code}" }) { region ->
            val complete = region.volumes.completedCount(state.saved)
            val total = region.volumes.size
            SectionIndexRow(
                title = region.name, count = if (complete == null) "—" else "$complete / $total",
                countDescription = if (complete == null) "Volume count unavailable" else volumeCompletion(complete, total),
                onClickLabel = "Show ${region.name} volumes",
            ) { onJump(region) }
        }
    }
}
