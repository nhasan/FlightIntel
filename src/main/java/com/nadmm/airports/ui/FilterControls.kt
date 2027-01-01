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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R

/** An independent toggle. FilterChip supplies the checkbox role and the only tap action. */
@Composable
internal fun FlightIntelToggleChip(
    label: String,
    checked: Boolean,
    showCheckmark: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    FilterChip(
        selected = checked,
        onClick = onClick,
        label = {
            if (showCheckmark) {
                // Measure the same 24 dp slot in both states so pixel rounding can't move adjacent chips.
                Box(contentAlignment = Alignment.CenterStart) {
                    if (checked) Icon(painterResource(R.drawable.ic_outline_check_24), null, Modifier.size(18.dp))
                    val shift = if (checked) 0.dp else (-12).dp
                    Text(label, Modifier.padding(start = 24.dp).offset(x = shift))
                }
            } else Text(label)
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = scheme.primaryContainer,
            selectedLabelColor = scheme.onPrimaryContainer,
        ),
        horizontalArrangement = Arrangement.Center,
        contentPadding = PaddingValues(horizontal = if (showCheckmark) 10.dp else 16.dp),
    )
}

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
internal data class FilterChoice<out T : Any>(val value: T?, val label: String, val count: Int) {
    companion object {
        fun all(count: Int) = FilterChoice(null, "All", count)
    }
}

/** Build options when the menu opens. A saved filter can be cleared while options are loading. */
@Composable
internal fun <T : Any> FilterMenuChip(
    title: String,
    value: T?,
    label: (T) -> String,
    onSelect: (T?) -> Unit,
    choicesAvailable: Boolean = true,
    revealSelection: Boolean = true,
    choices: () -> List<FilterChoice<T>>,
) {
    var expanded by remember(value) { mutableStateOf(false) }
    val chip = remember { BringIntoViewRequester() }
    LaunchedEffect(value, revealSelection) {
        if (value != null && revealSelection) chip.bringIntoView()
    }
    Box(Modifier.bringIntoViewRequester(chip)) {
        FilterChip(
            enabled = choicesAvailable || value != null,
            selected = value != null,
            onClick = { expanded = true },
            label = { Text(value?.let(label) ?: title) },
            trailingIcon = {
                Icon(
                    painterResource(R.drawable.ic_outline_arrow_drop_down_24),
                    "Choose ${title.lowercase()}", Modifier.size(18.dp),
                )
            },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            // Reopen at All even after picking a value far down a long menu.
            scrollState = remember(value) { ScrollState(0) },
        ) {
            // Saved obstacle filters can outlive the viewport data used to count choices.
            SingleChoiceMenuItems(
                options = if (choicesAvailable) choices() else listOf(null),
                isSelected = { it?.value == value },
                label = { if (it == null) "All" else "${it.label} (${it.count})" },
            ) { choice ->
                expanded = false
                onSelect(choice?.value)
            }
        }
    }
}
