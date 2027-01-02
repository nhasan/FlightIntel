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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.OptionalActionListItem
import com.nadmm.airports.ui.ScreenLayout
import com.nadmm.airports.ui.screenContentPadding

/** Leave room for a complete volume row beside the cycle dates, even in portrait. */
internal fun ScreenLayout.chartIndexWidth(width: Dp): Dp {
    if (!isTablet || !fitsTwoColumns(width, minWidth = 720.dp)) return 0.dp
    val scale = fontScale.coerceAtLeast(1f)
    return (width * 0.3f).coerceIn(320.dp * scale, 380.dp * scale)
}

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
    val colors = MaterialTheme.colorScheme
    LazyColumn(modifier, state = list, contentPadding = screenContentPadding(top = 8.dp)) {
        item("cycle") { summary() }
        item("heading") {
            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp).semantics(mergeDescendants = true) { heading() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Jump to region", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text("Complete", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            }
        }
        items(catalog.regions, key = { "region:${it.code}" }) { region ->
            val complete = region.volumes.completedCount(state.saved)
            val total = region.volumes.size
            OptionalActionListItem(
                onClick = { onJump(region) }, onClickLabel = "Show ${region.name} volumes",
                contentPadding = PaddingValues(vertical = 6.dp),
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (complete == null) "—" else "$complete / $total",
                            modifier = Modifier.clearAndSetSemantics {
                                contentDescription = if (complete == null) "Volume count unavailable"
                                    else volumeCompletion(complete, total)
                            },
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                        )
                        Icon(
                            painterResource(R.drawable.ic_outline_expand_more_24), null,
                            Modifier.size(20.dp).rotate(-90f), tint = colors.primary,
                        )
                    }
                },
            ) {
                Text(region.name, style = MaterialTheme.typography.bodyLarge, color = colors.primary)
            }
        }
    }
}
