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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Only standalone pages own a scroll area. Lazy items and map banners supply their own bounds. */
@Composable
internal fun EmptyStatePage(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().windowInsetsPadding(screenInsets).verticalScroll(rememberScrollState())
            .padding(ScreenPadding),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
internal fun FlightIntelEmptyState(
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    @DrawableRes icon: Int? = null,
    actions: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.padding(bottom = 8.dp).size(36.dp), tint = colors.primary)
        }
        if (title != null) {
            Text(
                title, Modifier.padding(bottom = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            )
        }
        Text(
            message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = if (title == null) colors.onSurface else colors.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) { actions() }
    }
}

@Composable
internal fun EmptyResultActions(
    clearSearch: (() -> Unit)? = null,
    clearFilters: (() -> Unit)? = null,
    returnToNow: (() -> Unit)? = null,
) {
    if (clearSearch != null) TextButton(onClick = clearSearch) { Text("Clear search") }
    if (clearFilters != null) TextButton(onClick = clearFilters) { Text("Clear filters") }
    if (returnToNow != null) TextButton(onClick = returnToNow) { Text("Return to Now") }
}
