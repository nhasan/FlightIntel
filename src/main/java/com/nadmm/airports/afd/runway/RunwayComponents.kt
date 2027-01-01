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

package com.nadmm.airports.afd.runway

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nadmm.airports.R
import com.nadmm.airports.afd.Chevron
import com.nadmm.airports.afd.LandingArea
import com.nadmm.airports.ui.facilityCardColors

private const val LabelWeight = 1.3f

@DrawableRes
internal fun LandingArea.symbol() = when {
    helipad -> R.drawable.helipad_24
    length > 10000 -> R.drawable.runway9_24
    length > 9000 -> R.drawable.runway8_24
    length > 8000 -> R.drawable.runway7_24
    length > 7000 -> R.drawable.runway6_24
    length > 6000 -> R.drawable.runway5_24
    length > 5000 -> R.drawable.runway4_24
    length > 4000 -> R.drawable.runway3_24
    length > 3000 -> R.drawable.runway2_24
    length > 2000 -> R.drawable.runway1_24
    else -> R.drawable.runway0_24
}

@Composable
internal fun LandingAreaIcon(area: LandingArea) {
    Icon(
        painterResource(area.symbol()), null,
        Modifier.size(26.dp).rotate(area.magneticHeading?.toFloat() ?: 0f),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun comparisonWidth() = with(LocalDensity.current) { MaterialTheme.typography.bodyLarge.fontSize.toDp() * 16 }

@Composable
internal fun RunwayFact(label: String, value: String?) {
    if (value == null) return
    RunwayFact(label) { Text(value, style = MaterialTheme.typography.bodyLarge) }
}

@Composable
internal fun RunwayFact(label: String, content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Label(label, Modifier.padding(end = 12.dp))
        content()
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun TableDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@Composable
internal fun ComparisonCard(
    table: EndTable,
    header: String? = null,
    descriptions: List<String> = emptyList(),
    openIls: ((RunwayEnd) -> Unit)? = null,
) {
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            // Keep each end with its readings when large type leaves too little room for three columns.
            val stacked = table.ends.size > 1 && maxWidth < comparisonWidth()
            val compact = !stacked && table.ends.size > 1 && maxWidth < comparisonWidth() * 1.25f
            Column(Modifier.fillMaxWidth()) {
                if (stacked) {
                    if (header != null) Label(header, Modifier.padding(vertical = 4.dp))
                    val populated = table.ends.indices.filter { i -> table.rows.any { it.values[i] != null } }
                    for (i in populated) {
                        val end = table.ends[i]
                        if (i != populated.first()) TableDivider()
                        Text(
                            "Runway ${end.id}", Modifier.padding(vertical = 6.dp).semantics { heading() },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        for (row in table.rows) {
                            val value = row.values[i] ?: continue
                            if (row.ils && end.aids.hasIlsDetails && openIls != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Label(row.label, Modifier.weight(1f))
                                    Reading(row, end, value, Modifier.weight(1f), openIls)
                                }
                            } else RunwayFact(row.label, value)
                        }
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Label(header ?: "Runway", Modifier.weight(LabelWeight))
                        for (end in table.ends) {
                            Text(
                                end.id, Modifier.weight(1f).semantics { heading() }, textAlign = TextAlign.End,
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    TableDivider()
                    for (row in table.rows) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 30.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Label(row.label, Modifier.weight(LabelWeight).padding(vertical = 4.dp))
                            table.ends.forEachIndexed { i, end ->
                                Reading(row, end, row.values[i], Modifier.weight(1f), openIls, compact)
                            }
                        }
                    }
                }
                if (descriptions.isNotEmpty()) {
                    TableDivider()
                    for (description in descriptions) Label(description, Modifier.padding(top = 8.dp, bottom = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun Reading(
    row: ComparisonRow, end: RunwayEnd, value: String?, modifier: Modifier, openIls: ((RunwayEnd) -> Unit)?,
    compact: Boolean = false,
) {
    val type = MaterialTheme.typography
    if (row.ils && end.aids.hasIlsDetails && value != null && openIls != null) {
        Surface(
            onClick = { openIls(end) },
            modifier = modifier.heightIn(min = 48.dp).semantics {
                role = Role.Button
                onClick(label = "Show $value details for runway ${end.id}", action = null)
            },
            shape = MaterialTheme.shapes.small, color = Color.Transparent,
        ) {
            Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    value, Modifier.weight(1f, fill = false), textAlign = TextAlign.End,
                    style = type.titleSmall, color = MaterialTheme.colorScheme.primary,
                )
                Chevron()
            }
        }
    } else {
        val style = if (compact) type.bodyMedium else type.bodyLarge
        val reading = if (compact) value?.replace(", ", "\n") else value
        Text(
            reading?.replace("Non-", "Non-\u200B") ?: "—",
            modifier.padding(vertical = 3.dp).clearAndSetSemantics {
                contentDescription = "Runway ${end.id}, ${row.label}, ${value ?: "not listed"}"
            },
            textAlign = TextAlign.End, style = style.copy(letterSpacing = 0.sp, lineBreak = LineBreak.Heading),
            color = if (value == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (value == "Right") FontWeight.SemiBold else null,
        )
    }
}
