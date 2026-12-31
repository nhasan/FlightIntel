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

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** A missing destination or a transfer in progress leaves a readable row with no button action. */
@Composable
internal fun OptionalActionListItem(
    onClick: (() -> Unit)?,
    onClickLabel: String? = null,
    contentPadding: PaddingValues = ListItemDefaults.ContentPadding,
    supportingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val modifier = Modifier.heightIn(min = 48.dp)
    val colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    if (onClick == null) {
        ListItem(
            modifier = modifier, colors = colors, contentPadding = contentPadding,
            verticalAlignment = Alignment.CenterVertically, supportingContent = supportingContent,
            trailingContent = trailingContent, content = content,
        )
    } else {
        ListItem(
            onClick = onClick,
            modifier = modifier.semantics {
                role = Role.Button
                if (onClickLabel != null) onClick(label = onClickLabel, action = null)
            },
            colors = colors, contentPadding = contentPadding,
            verticalAlignment = Alignment.CenterVertically, supportingContent = supportingContent,
            trailingContent = trailingContent, content = content,
        )
    }
}
