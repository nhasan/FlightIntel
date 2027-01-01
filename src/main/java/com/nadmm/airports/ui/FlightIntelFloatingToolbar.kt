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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalFloatingToolbar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Size in dp shared with the map's placement and clearance calculations. */
internal const val TOOLBAR_BUTTON_SIZE = 48f

@Composable
internal fun FlightIntelFloatingToolbar(
    horizontal: Boolean, modifier: Modifier = Modifier, overMap: Boolean = false,
    buttons: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
        toolbarContainerColor = scheme.surfaceContainerHigh.copy(alpha = if (overMap) 0.8f else 1f),
        toolbarContentColor = scheme.onSurface,
    )
    val elevation = if (overMap) 3.dp else 0.dp
    // Material 3 attaches a collapse action to the main slot. Leave it empty for
    // these fixed toolbars so only the buttons and their tooltips are announced.
    if (horizontal) {
        HorizontalFloatingToolbar(
            expanded = true, modifier = modifier.height(TOOLBAR_BUTTON_SIZE.dp),
            colors = colors, contentPadding = PaddingValues(0.dp), expandedShadowElevation = elevation,
            leadingContent = { buttons() },
        ) {}
    } else {
        VerticalFloatingToolbar(
            expanded = true, modifier = modifier.width(TOOLBAR_BUTTON_SIZE.dp),
            colors = colors, contentPadding = PaddingValues(0.dp), expandedShadowElevation = elevation,
            leadingContent = { buttons() },
        ) {}
    }
}

@Composable
internal fun FloatingToolbarButton(@DrawableRes icon: Int, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    TooltipIconButton(
        icon, label, Modifier.size(TOOLBAR_BUTTON_SIZE.dp), enabled = enabled, above = true,
        iconModifier = Modifier.size(24.dp), onClick = onClick,
    )
}
