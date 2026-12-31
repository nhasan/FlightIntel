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

package com.nadmm.airports.wx.taf

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nadmm.airports.wx.ReportCard
import com.nadmm.airports.wx.contentColor
import kotlin.math.roundToInt

@Composable
internal fun TafTimeline(details: TafDetails, now: Long, open: (TafPeriod) -> Unit) {
    val active = now in details.taf.validTimeFrom..<details.taf.validTimeTo
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val marker = MaterialTheme.colorScheme.onSurface
    ReportCard {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "Flight category", Modifier.alignByBaseline().padding(end = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            if (active) {
                Text(
                    "Now ${details.time(now)} ${details.timeZone(now)}", Modifier.alignByBaseline(),
                    style = MaterialTheme.typography.bodyMedium, color = muted,
                )
            }
        }
        Column(Modifier.fillMaxWidth().drawBehind {
            if (active) {
                val tip = details.fraction(now) * size.width
                val half = 5.dp.toPx()
                drawPath(Path().apply {
                    moveTo(tip - half, 0f)
                    lineTo(tip + half, 0f)
                    lineTo(tip, 7.dp.toPx())
                    close()
                }, marker)
            }
        }.padding(top = if (active) 8.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for ([index, row] in details.tracks.withIndex()) {
                if (index == 1) {
                    Text(
                        details.conditionalLabel, style = MaterialTheme.typography.labelSmall,
                        color = muted, modifier = Modifier.padding(top = 2.dp),
                    )
                }
                // Keep short periods proportional. Compose expands touch targets independently.
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                    ForecastTrack(details, row, open)
                }
            }
            TimelineLabels(details)
        }
    }
}

/** Use the full validity interval for every row, including gaps and overlapping changes. */
@Composable
private fun ForecastTrack(details: TafDetails, periods: List<TafPeriod>, open: (TafPeriod) -> Unit) {
    val line = MaterialTheme.colorScheme.outlineVariant
    val measure = rememberTextMeasurer()
    val regular = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
    val compact = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
    Layout(
        modifier = Modifier.fillMaxWidth().drawBehind {
            drawLine(line, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx())
        },
        content = {
            for (period in periods) {
                val groups = period.groups.joinToString { "${it.label}, ${it.category.label}" }
                val description = "$groups, ${details.range(period.from, period.to)}"
                val tint = period.category.contentColor()
                Surface(
                    onClick = { open(period) },
                    modifier = Modifier.semantics {
                        role = Role.Button
                        contentDescription = description
                        onClick(label = "Show forecast period", action = null)
                    },
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = tint,
                ) {
                    BoxWithConstraints(
                        Modifier.heightIn(min = 36.dp).background(tint.copy(alpha = 0.14f))
                            .drawBehind {
                                val bottom = 4.dp.toPx()
                                drawRect(tint, Offset(0f, size.height - bottom), Size(size.width, bottom))
                            }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val category = period.category.label
                        val chance = period.probability?.takeUnless { it == details.sharedProbability }
                        val label = chance?.let { "$category $it%" }
                            ?.takeIf { measure.measure(it, compact).size.width <= constraints.maxWidth } ?: category
                        val style = if (measure.measure(label, regular).size.width <= constraints.maxWidth) regular else compact
                        // Keep the spoken description even when a period is too short for a label.
                        if (measure.measure(label, style).size.width <= constraints.maxWidth) {
                            Text(
                                label, Modifier.clearAndSetSemantics { }.padding(bottom = 2.dp),
                                style = style, maxLines = 1,
                            )
                        }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val gap = 2.dp.roundToPx()
        val items = measurables.mapIndexed { i, measurable ->
            val [start, size] = details.timelinePlacement(periods[i], width, gap)
            start to measurable.measure(Constraints.fixedWidth(size))
        }
        val height = items.maxOfOrNull { it.second.height } ?: 0
        layout(width, height) {
            for ([x, child] in items) child.place(x, (height - child.height) / 2)
        }
    }
}

/** Pixel offset and width, leaving a gap at changes and at least one pixel for short periods. */
internal fun TafDetails.timelinePlacement(period: TafPeriod, width: Int, gap: Int): Pair<Int, Int> {
    val start = (fraction(period.from) * width).roundToInt().coerceAtMost((width - 1).coerceAtLeast(0))
    val end = (fraction(period.to) * width).roundToInt()
    return start to (end - start - if (end < width) gap else 0).coerceAtLeast(1)
}

/** Label actual change times, reserving both endpoints first so adjacent labels never collide. */
@Composable
private fun TimelineLabels(details: TafDetails) {
    val times = listOf(details.taf.validTimeFrom) +
        details.tracks.first().map { it.from }.filter { it > details.taf.validTimeFrom } + details.taf.validTimeTo
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            for (time in times) {
                Text(
                    details.time(time), style = MaterialTheme.typography.labelSmall, maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val labels = measurables.map { it.measure(Constraints()) }
        val gap = 6.dp.roundToPx()
        layout(width, labels.maxOf { it.height }) {
            labels.first().place(0, 0)
            var right = labels.first().width
            val last = width - labels.last().width
            for (i in 1 until labels.lastIndex) {
                val child = labels[i]
                val boundary = (details.fraction(times[i]) * width).roundToInt()
                val earliest = right + gap
                val latest = last - gap - child.width
                if (earliest > latest) break
                // Near the edges, let a label sit to one side of its change.
                val x = (boundary - child.width / 2).coerceIn(earliest, latest)
                if (boundary in (x - gap)..(x + child.width + gap)) {
                    child.place(x, 0)
                    right = x + child.width
                }
            }
            labels.last().place(last, 0)
        }
    }
}
