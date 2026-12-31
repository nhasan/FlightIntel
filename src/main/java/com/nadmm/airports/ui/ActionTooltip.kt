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

import androidx.annotation.DrawableRes
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.nadmm.airports.R

/** Place labels below toolbar actions and above controls near the bottom of the screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActionTooltip(label: String, above: Boolean = false, content: @Composable () -> Unit) {
    val position = if (above) TooltipAnchorPosition.Above else TooltipAnchorPosition.Below
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(position),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        content = content,
    )
}

@Composable
internal fun TooltipIconButton(
    @DrawableRes icon: Int,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    above: Boolean = false,
    iconModifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    ActionTooltip(label, above) {
        IconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
            Icon(painterResource(icon), contentDescription = label, modifier = iconModifier)
        }
    }
}

@Composable
internal fun ToolbarNavigationIcon(drawer: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    TooltipIconButton(
        if (drawer) R.drawable.ic_outline_menu_24 else R.drawable.ic_outline_arrow_back_24,
        if (drawer) stringResource(R.string.drawer_open) else "Back",
        enabled = enabled, onClick = onClick,
    )
}
