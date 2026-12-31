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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R

@Composable
internal fun ExpandableSection(
    title: String, expanded: Boolean, toggle: (() -> Unit)?, revealOnExpand: Boolean = true,
    summary: String? = null, count: Int? = null, compact: Boolean = false, stackSummary: Boolean = false,
    content: @Composable () -> Unit,
) {
    val requester = remember { BringIntoViewRequester() }
    // Only a tap should move the list. Restoring several open groups must leave the reader's place intact.
    var reveal by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(requester)) {
        val header = Modifier.heightIn(min = if (compact) 48.dp else 52.dp).semantics {
            heading()
            if (toggle != null) {
                role = Role.Button
                stateDescription = if (expanded) "Expanded" else "Collapsed"
            }
        }
        val colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        val padding = PaddingValues(
            start = 16.dp, end = if (compact && toggle != null) 10.dp else 16.dp, top = 10.dp, bottom = 10.dp,
        )
        val label = @Composable { SectionLabel(title, summary, compact, stackSummary) }
        val counter = count?.let {
            @Composable { Text(it.toString(), style = MaterialTheme.typography.bodyMedium) }
        }
        if (toggle == null) {
            ListItem(
                modifier = header, colors = colors, contentPadding = padding, trailingContent = counter, content = label,
            )
        } else {
            ListItem(
                onClick = {
                    reveal = !expanded && revealOnExpand
                    toggle()
                },
                modifier = header, colors = colors, contentPadding = padding,
                verticalAlignment = Alignment.CenterVertically,
                trailingContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        counter?.invoke()
                        Icon(
                            painterResource(R.drawable.ic_outline_expand_more_24), null,
                            Modifier.size(20.dp).rotate(if (expanded) 180f else 0f),
                        )
                    }
                },
                content = label,
            )
        }
        if (expanded && toggle != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            content()
            LaunchedEffect(Unit) {
                if (reveal) {
                    reveal = false
                    requester.bringIntoView()
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(title: String, summary: String?, compact: Boolean, stackSummary: Boolean) {
    val type = MaterialTheme.typography
    val style = if (compact) type.bodyLarge else type.titleMedium
    if (summary == null) {
        Text(title, style = style)
        return
    }
    FlowRow(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically, maxItemsInEachRow = if (stackSummary) 1 else 2,
    ) {
        Text(title, Modifier.padding(end = 8.dp), style = style)
        Text(summary, style = type.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
