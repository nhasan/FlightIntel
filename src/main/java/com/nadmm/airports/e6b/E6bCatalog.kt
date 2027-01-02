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

package com.nadmm.airports.e6b

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.FlightIntelEmptyState
import com.nadmm.airports.ui.NoticeSearchField
import com.nadmm.airports.ui.ScreenPadding
import com.nadmm.airports.ui.SearchFieldState
import com.nadmm.airports.ui.rememberNoticeSearchFocus
import com.nadmm.airports.ui.screenContentPadding

@Composable
internal fun E6bCatalog(
    search: SearchFieldState,
    recents: List<E6bCalculator>,
    selected: E6bEntry?,
    catalog: LazyListState,
    matches: LazyListState,
    modifier: Modifier,
    onOpen: (E6bEntry) -> Unit,
) {
    val focus = LocalFocusManager.current
    val requester = rememberNoticeSearchFocus(search.open)
    val query = search.query.orEmpty()
    val groups = remember(query) {
        E6bMenus.groups.mapNotNull { group ->
            val rows = group.entries.filter { E6bMenus.matches(it, query) }
            if (rows.isEmpty()) null else group to rows
        }
    }
    val converter = E6bMenus.converter.takeIf { E6bMenus.matches(it, query) }
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (search.open) {
            NoticeSearchField(
                "Search calculators", search.field, requester,
                onClose = {
                    focus.clearFocus()
                    search.close()
                },
            )
        }
        LazyColumn(
            modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
            state = if (query.isBlank()) catalog else matches,
            contentPadding = screenContentPadding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(ScreenPadding),
        ) {
            if (converter != null) item("converter") {
                val colors = MaterialTheme.colorScheme
                val active = converter == selected
                val tint = if (active) colors.onPrimaryContainer else colors.onSecondaryContainer
                ListItem(
                    onClick = { onOpen(converter) },
                    modifier = Modifier.catalogRow(converter, selected),
                    shapes = ListItemDefaults.shapes(shape = MaterialTheme.shapes.medium),
                    colors = ListItemDefaults.colors(
                        containerColor = when {
                            active -> colors.primaryContainer
                            selected != null -> colors.surfaceContainer
                            else -> colors.secondaryContainer
                        },
                        contentColor = tint,
                        leadingContentColor = tint,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    leadingContent = converter.icon?.let { { Icon(painterResource(it), null, Modifier.size(24.dp)) } },
                    trailingContent = if (selected == null) { { CatalogChevron() } } else null,
                ) { Text(converter.title, style = MaterialTheme.typography.titleMedium) }
            }
            if (recents.isNotEmpty() && query.isBlank()) item("recent") {
                CatalogGroup("Recently used", R.drawable.ic_outline_history_24, recents, selected, onOpen)
            }
            for ((val group = first, val entries = second) in groups) {
                item(group.key) { CatalogGroup(group.title, group.icon, entries, selected, onOpen) }
            }
            if (groups.isEmpty() && converter == null) item("empty") {
                FlightIntelEmptyState("No matching calculators", Modifier.fillMaxWidth().padding(vertical = ScreenPadding))
            }
        }
    }
}

@Composable
private fun CatalogGroup(
    title: String,
    icon: Int?,
    entries: List<E6bEntry>,
    selected: E6bEntry?,
    onOpen: (E6bEntry) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.semantics(mergeDescendants = true) { heading() },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(
                painterResource(icon), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            for ((val index, val entry = value) in entries.withIndex()) {
                key(entry.key) {
                    val active = entry == selected
                    val colors = MaterialTheme.colorScheme
                    SegmentedListItem(
                        onClick = { onOpen(entry) },
                        modifier = Modifier.catalogRow(entry, selected),
                        shapes = ListItemDefaults.segmentedShapes(index, entries.size),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = if (active) colors.primaryContainer else colors.surfaceContainer,
                            contentColor = if (active) colors.onPrimaryContainer else colors.onSurface,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        leadingContent = entry.icon?.let { { Icon(painterResource(it), null, Modifier.size(24.dp)) } },
                        trailingContent = if (selected == null) { { CatalogChevron() } } else null,
                    ) {
                        val style = if (active) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge
                        Text(entry.title, style = style)
                    }
                }
            }
        }
    }
}

private fun Modifier.catalogRow(entry: E6bEntry, current: E6bEntry?) =
    heightIn(min = 52.dp).semantics {
        role = Role.Button
        if (current != null) selected = entry == current
    }

@Composable
private fun CatalogChevron() {
    Icon(painterResource(R.drawable.ic_outline_expand_more_24), null, Modifier.size(20.dp).rotate(-90f))
}
