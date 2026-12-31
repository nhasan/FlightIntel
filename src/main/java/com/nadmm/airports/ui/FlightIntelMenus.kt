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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.nadmm.airports.R

/** Share the radio group between popup, exposed and in-window menus. Each host owns dismissal. */
@Composable
internal fun <T> SingleChoiceMenuItems(
    options: List<T>,
    isSelected: (T) -> Boolean,
    label: (T) -> String,
    enabled: (T) -> Boolean = { true },
    onSelect: (T) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = MenuDefaults.selectableItemColors(
        selectedContainerColor = scheme.primaryContainer,
        selectedTextColor = scheme.onPrimaryContainer,
        selectedLeadingIconColor = scheme.onPrimaryContainer,
    )
    Column(Modifier.selectableGroup()) {
        options.forEachIndexed { index, option ->
            SelectableDropdownMenuItem(
                selected = isSelected(option),
                onClick = { onSelect(option) },
                text = { Text(label(option)) },
                shapes = MenuDefaults.itemShape(index, options.size),
                enabled = enabled(option),
                colors = colors,
                selectedLeadingIcon = { Icon(painterResource(R.drawable.ic_outline_check_24), null) },
            )
        }
    }
}
