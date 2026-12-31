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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R

/** Keep Clear filters reachable even when long selections push chips offscreen. */
@Composable
internal fun FilterChipRow(
    clear: (() -> Unit)? = null,
    scroll: ScrollState = rememberScrollState(),
    horizontalPadding: Dp = 8.dp,
    content: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).horizontalScroll(scroll).padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
        if (clear != null) TextButton(onClick = clear) { Text("Clear filters") }
    }
}

/** A null value means All. The count includes the other filters but excludes this one. */
internal data class FilterChoice<out T : Any>(val value: T?, val label: String, val count: Int)

/** Build options when the menu opens. A saved filter can be cleared while options are loading. */
@Composable
internal fun <T : Any> FilterMenuChip(
    title: String,
    value: T?,
    label: (T) -> String,
    onSelect: (T?) -> Unit,
    modifier: Modifier = Modifier,
    menuEnabled: Boolean = true,
    choices: () -> List<FilterChoice<T>>,
) {
    var expanded by remember(menuEnabled) { mutableStateOf(false) }
    val field = title.lowercase()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box {
            FilterChip(
                enabled = menuEnabled,
                selected = value != null,
                onClick = { expanded = true },
                label = { Text(value?.let(label) ?: title) },
                trailingIcon = {
                    Icon(painterResource(R.drawable.ic_outline_arrow_drop_down_24), "Choose $field", Modifier.size(18.dp))
                },
            )
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                for ([key, text, count] in choices()) {
                    DropdownMenuItem(
                        text = { Text("$text ($count)") },
                        modifier = Modifier.semantics { selected = key == value },
                        trailingIcon = if (key == value) {
                            { Icon(painterResource(R.drawable.ic_outline_check_24), null) }
                        } else null,
                        onClick = {
                            expanded = false
                            onSelect(key)
                        },
                    )
                }
            }
        }
        if (value != null) {
            TooltipIconButton(
                R.drawable.ic_cancel_24, "Clear $field filter", modifier = Modifier.size(48.dp),
                iconModifier = Modifier.size(20.dp),
            ) { onSelect(null) }
        }
    }
}
