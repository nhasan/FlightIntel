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

package com.nadmm.airports.checklists.viewer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.checklists.StoredSection

@Composable
internal fun SectionHeader(
    section: StoredSection,
    expanded: Boolean,
    onToggle: () -> Unit,
    onReset: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val done = section.checkedCount
    val total = section.items.size
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)
            .clip(MaterialTheme.shapes.large)
            .clickable(
                onClickLabel = if (expanded) "Collapse" else "Expand",
                role = Role.Button,
                onClick = onToggle,
            )
            .semantics {
                heading()
                stateDescription = if (expanded) "Expanded" else "Collapsed"
            }
            .heightIn(min = 48.dp)
            .padding(start = 12.dp, end = 8.dp),
    ) {
        ChecklistPair(Modifier.weight(1f).padding(end = 8.dp), endWhenStacked = false) {
            Text(section.name, style = MaterialTheme.typography.titleSmall)
            if (total > 0) {
                Text(
                    if (done == total) "Done" else "$done of $total",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        if (done > 0 && onReset != null) {
            TextButton(onClick = onReset, modifier = Modifier.semantics {
                contentDescription = "Reset ${section.name}"
            }) {
                Text(stringResource(R.string.reset))
            }
        }
        Icon(painterResource(R.drawable.ic_outline_expand_more_24), contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.rotate(rotation))
    }
}

/** Only the whole row toggles. In preview even the checkbox is a read-only indicator. */
@Composable
internal fun ItemRow(row: Line.Item, isNext: Boolean, onToggle: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val stored = row.item
    val item = stored.item
    val scheme = MaterialTheme.colorScheme
    val shapes = ListItemDefaults.segmentedShapes(row.index, row.count)
    val colors = ListItemDefaults.segmentedColors(
        containerColor = if (isNext) scheme.secondaryContainer else scheme.surfaceContainerHigh,
        contentColor = if (isNext) scheme.onSecondaryContainer else scheme.onSurface,
        selectedContainerColor = scheme.surfaceContainerHigh,
        selectedContentColor = scheme.onSurfaceVariant,
    )
    val layout = modifier.padding(horizontal = 16.dp).heightIn(min = 52.dp)
    val padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
    val indicator = @Composable { Checkbox(checked = stored.checked, onCheckedChange = null) }
    val content = @Composable {
        ChecklistPair(Modifier.fillMaxWidth(), endWhenStacked = true) {
            Text(
                item.challenge, style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (item.memory) FontWeight.Bold else FontWeight.Normal,
                modifier = if (item.memory) Modifier.semantics {
                    contentDescription = "${item.challenge}, memory item"
                } else Modifier,
            )
            if (item.response.isNotEmpty()) {
                Text(item.response, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
            }
        }
    }
    if (onToggle == null) {
        SegmentedListItem(
            shapes = shapes, modifier = layout, colors = colors, contentPadding = padding,
            verticalAlignment = Alignment.CenterVertically, leadingContent = indicator, content = content,
        )
    } else {
        SegmentedListItem(
            checked = stored.checked, onCheckedChange = onToggle,
            // Checking a line must preserve its position in the section's outline.
            shapes = shapes.copy(selectedShape = shapes.shape), modifier = layout, colors = colors,
            contentPadding = padding, verticalAlignment = Alignment.CenterVertically,
            leadingContent = indicator, content = content,
        )
    }
}

/** Measure both texts with the full available width so neither is squeezed into a narrow column. */
@Composable
private fun ChecklistPair(modifier: Modifier, endWhenStacked: Boolean, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { children, constraints ->
        val width = constraints.maxWidth
        val limit = Constraints(maxWidth = width)
        val label = children.first().measure(limit)
        val value = children.getOrNull(1)?.measure(limit)
        val stack = value != null && label.width + 12.dp.roundToPx() + value.width > width
        val secondHeight = value?.height ?: 0
        val height = if (stack) label.height + 2.dp.roundToPx() + secondHeight else maxOf(label.height, secondHeight)
        layout(width, height) {
            label.placeRelative(0, if (stack) 0 else (height - label.height) / 2)
            if (value != null) {
                val x = if (stack && !endWhenStacked) 0 else width - value.width
                value.placeRelative(x, if (stack) height - value.height else (height - value.height) / 2)
            }
        }
    }
}
