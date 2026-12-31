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

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R

/** Keep the body separate so a lazy list can compose its rows individually. A null toggle is a static heading. */
@Composable
internal fun ExpandableHeader(
    expanded: Boolean,
    onToggle: (() -> Unit)?,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onClickLabel: String? = null,
    chevronSize: Dp = 24.dp,
    trailingContent: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val header = modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
        heading()
        if (onToggle != null) {
            role = Role.Button
            stateDescription = if (expanded) "Expanded" else "Collapsed"
            onClick(label = onClickLabel ?: if (expanded) "Collapse" else "Expand", action = null)
        }
    }
    val colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    if (onToggle == null) {
        ListItem(
            modifier = header, colors = colors, contentPadding = contentPadding,
            verticalAlignment = Alignment.CenterVertically, trailingContent = trailingContent, content = content,
        )
        return
    }
    // ListItem reduces the minimum touch target in its trailing slot. Keep adjacent actions full sized.
    val actionSize = LocalMinimumInteractiveComponentSize.current
    ListItem(
        onClick = onToggle,
        modifier = header, colors = colors, contentPadding = contentPadding,
        verticalAlignment = Alignment.CenterVertically,
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (trailingContent != null) {
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides actionSize) {
                        trailingContent()
                    }
                }
                val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
                Icon(
                    painterResource(R.drawable.ic_outline_expand_more_24), null,
                    Modifier.padding(start = if (trailingContent == null) 0.dp else 8.dp)
                        .size(chevronSize).rotate(rotation),
                )
            }
        },
        content = content,
    )
}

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
        ExpandableHeader(
            expanded = expanded,
            onToggle = toggle?.let { change ->
                {
                    reveal = !expanded && revealOnExpand
                    change()
                }
            },
            modifier = Modifier.heightIn(min = if (compact) 48.dp else 52.dp),
            contentPadding = PaddingValues(
                start = 16.dp, end = if (compact && toggle != null) 10.dp else 16.dp, top = 10.dp, bottom = 10.dp,
            ),
            chevronSize = 20.dp,
            trailingContent = count?.let {
                @Composable { Text(it.toString(), style = MaterialTheme.typography.bodyMedium) }
            },
        ) { SectionLabel(title, summary, compact, stackSummary) }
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
