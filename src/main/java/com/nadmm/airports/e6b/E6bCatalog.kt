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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.NoticeSearchField
import com.nadmm.airports.ui.SearchFieldState
import com.nadmm.airports.ui.rememberNoticeSearchFocus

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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (converter != null) item("converter") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    CatalogRow(converter, selected, onOpen)
                }
            }
            if (recents.isNotEmpty() && query.isBlank()) item("recent") {
                CatalogGroup("Recently used", R.drawable.ic_outline_history_24, recents, null, onOpen)
            }
            for ([group, entries] in groups) {
                item(group.key) { CatalogGroup(group.title, group.icon, entries, selected, onOpen) }
            }
            if (groups.isEmpty() && converter == null) item {
                Text("No matching calculators", Modifier.padding(vertical = 16.dp))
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
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column {
                entries.forEachIndexed { index, entry ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    CatalogRow(entry, selected, onOpen)
                }
            }
        }
    }
}

@Composable
private fun CatalogRow(entry: E6bEntry, current: E6bEntry?, onOpen: (E6bEntry) -> Unit) {
    val active = entry == current
    Row(
        Modifier.fillMaxWidth()
            .background(if (active) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
            .semantics { if (current != null) selected = active }
            .clickable(role = Role.Button) { onOpen(entry) }
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        entry.icon?.let { Icon(painterResource(it), null, Modifier.size(24.dp)) }
        Text(
            entry.title, Modifier.weight(1f),
            style = if (active || entry is E6bUnitConverter) MaterialTheme.typography.titleMedium
                else MaterialTheme.typography.bodyLarge,
        )
        Icon(
            painterResource(R.drawable.ic_outline_expand_more_24), null, Modifier.size(20.dp).rotate(-90f),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
