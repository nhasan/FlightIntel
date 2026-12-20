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

package com.nadmm.airports.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nadmm.airports.notams.NotamChange

@Composable
internal fun NoticeChangeBadge(change: NotamChange?, compact: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val [background, foreground] = when (change) {
        NotamChange.NEW -> colors.primary to colors.onPrimary
        NotamChange.MODIFIED -> colors.onTertiaryContainer to colors.tertiaryContainer
        null -> return
    }
    Surface(color = background, contentColor = foreground, shape = MaterialTheme.shapes.small) {
        Text(change.label, Modifier.padding(horizontal = if (compact) 5.dp else 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun NoticeChangeChips(
    counts: Map<NotamChange?, Int>,
    selected: Set<NotamChange>,
    onSelect: (Set<NotamChange>) -> Unit,
) {
    for (change in NotamChange.entries) {
        val checked = change in selected
        FilterChip(
            selected = checked,
            onClick = { onSelect(if (checked) selected - change else selected + change) },
            label = { Text("${change.label} ${counts[change] ?: 0}") },
        )
    }
}
