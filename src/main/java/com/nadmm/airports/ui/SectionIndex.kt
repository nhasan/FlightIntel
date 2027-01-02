/*
 * FlightIntel for Pilots
 *
 * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R

/** Leave room for the list beside its index, even in portrait. */
internal fun ScreenLayout.sectionIndexWidth(width: Dp, minWidth: Dp = 320.dp): Dp {
    if (!isTablet || !fitsTwoColumns(width, minWidth = 720.dp)) return 0.dp
    val scale = fontScale.coerceAtLeast(1f)
    return (width * 0.3f).coerceIn(minWidth * scale, 380.dp * scale)
}

@Composable
internal fun SectionIndexHeading(title: String, countLabel: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp).semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(countLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SectionIndexRow(
    title: String, count: String, countDescription: String, onClickLabel: String,
    selected: Boolean = false, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tint = if (selected) colors.onPrimaryContainer else colors.primary
    OptionalActionListItem(
        onClick = onClick, onClickLabel = onClickLabel,
        modifier = if (selected) Modifier.background(colors.primaryContainer, MaterialTheme.shapes.medium) else Modifier,
        contentPadding = PaddingValues(horizontal = if (selected) 8.dp else 0.dp, vertical = 6.dp),
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    count, Modifier.clearAndSetSemantics { contentDescription = countDescription },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selected) tint else colors.onSurfaceVariant,
                )
                Icon(
                    painterResource(R.drawable.ic_outline_expand_more_24), null,
                    Modifier.size(20.dp).rotate(-90f), tint = tint,
                )
            }
        },
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}
