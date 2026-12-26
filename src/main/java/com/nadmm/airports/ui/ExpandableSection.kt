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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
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
        val action = if (toggle == null) Modifier else Modifier.clickable(role = Role.Button) {
            reveal = !expanded && revealOnExpand
            toggle()
        }.semantics {
            stateDescription = if (expanded) "Expanded" else "Collapsed"
        }
        val paddingEnd = if (compact && toggle != null) 10.dp else 16.dp
        Row(
            Modifier.fillMaxWidth().then(action).semantics(mergeDescendants = true) { heading() }
                .heightIn(min = if (compact) 48.dp else 52.dp)
                .padding(start = 16.dp, end = paddingEnd, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (summary == null) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (count != null) {
                    Text(
                        count.toString(), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                FlowRow(
                    Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                    maxItemsInEachRow = if (stackSummary) 1 else 2,
                ) {
                    Text(
                        title, Modifier.padding(end = 8.dp),
                        style = if (compact) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        summary, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (toggle != null) {
                Icon(
                    painterResource(R.drawable.ic_outline_expand_more_24), null,
                    Modifier.size(20.dp).rotate(if (expanded) 180f else 0f), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
