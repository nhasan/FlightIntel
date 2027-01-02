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

package com.nadmm.airports.wx.metar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.wx.FlightCategory
import com.nadmm.airports.wx.ReportCard
import com.nadmm.airports.wx.StationDetails
import com.nadmm.airports.wx.contentColor
import com.nadmm.airports.wx.utils.reported
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

private data class Reading(val text: String, val amount: Float? = null, val open: Boolean = false)

private val unavailable = Reading("Not reported")

private fun Metar.ceilingReading(): Reading = when (val layer = ceiling) {
    null -> unavailable
    MetarCeiling.Clear -> Reading("No ceiling", open = true)
    is MetarCeiling.CloudBase -> {
        val feet = layer.feet.toFloat()
        Reading(FormatUtils.formatFeetAgl(feet), feet)
    }
    is MetarCeiling.VerticalVisibility -> layer.feet?.toFloat()?.let {
        Reading("Vertical visibility ${FormatUtils.formatFeetAgl(it)}", it)
    } ?: Reading("Indefinite")
}

private fun Metar.visibilityReading() = when {
    !visibilitySM.reported || visibilitySM < 0 -> unavailable
    visibilityAboveTen -> Reading("10+ SM", open = true)
    else -> Reading(FormatUtils.formatStatuteMiles(visibilitySM), visibilitySM)
}

internal val Metar.historyCeiling get() = ceilingReading().text
internal val Metar.historyVisibility get() = visibilityReading().text

/** Each point's height is its (possibly fractional) row number. Missing values leave a gap. */
internal class HistoryTrack(val labels: List<String>, val rows: List<Float?>, val numeric: Boolean = false) {
    fun hasStem(row: Float) = numeric && row >= labels.size - 3
}

private fun List<Reading>.track(openLabel: String, increment: Float): HistoryTrack {
    val highest = mapNotNull { it.amount }.maxOrNull()
    val maximum = highest?.let { ceil(it / increment).coerceAtLeast(1f) * increment }
    val hasOpen = any { it.open }
    val labels = buildList {
        if (hasOpen) add(openLabel)
        if (maximum != null) {
            add(FormatUtils.formatNumber(maximum))
            add(FormatUtils.formatNumber(maximum / 2))
            add("0")
        }
    }
    // No ceiling and 10+ are distinct from any value on the numeric scale.
    val rows = map { reading ->
        when {
            reading.open -> 0f
            reading.amount == null || maximum == null -> null
            else -> labels.lastIndex - 2f * (reading.amount / maximum)
        }
    }
    return HistoryTrack(labels, rows, numeric = maximum != null)
}

internal class HistoryPlot(observations: List<Metar>, start: Long, end: Long, details: StationDetails? = null) {
    val positions = observations.map {
        ((it.observationTime - start).toFloat() / (end - start).coerceAtLeast(1)).coerceIn(0f, 1f)
    }
    val categories = observations.map { FlightCategory.of(it.flightCategory) }
    val category = run {
        val levels = buildList {
            addAll(listOf(FlightCategory.VFR, FlightCategory.MVFR, FlightCategory.IFR, FlightCategory.LIFR))
            if (FlightCategory.UNKNOWN in categories) add(FlightCategory.UNKNOWN)
        }
        HistoryTrack(levels.map { it.label }, categories.map { levels.indexOf(it).toFloat() })
    }
    val ceiling = observations.map { it.ceilingReading() }.track("None", 1000f)
    val visibility = observations.map { it.visibilityReading() }.track("10+", 10f)
    val wind = HistoryWindTrack(observations, details, positions)

    /** A SPECI can share a time with a routine report. Break ties by the tapped track's height. */
    fun nearest(fraction: Float, track: HistoryTrack, row: Float): Int? =
        positions.indices.filter { track.rows[it] != null }
            .minWithOrNull(compareBy<Int> { abs(positions[it] - fraction) }
                .thenBy { abs(checkNotNull(track.rows[it]) - row) })
}

private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val zonedClock = DateTimeFormatter.ofPattern("HH:mm z", Locale.US)

internal fun historyTicks(start: Long, end: Long, zone: ZoneId): List<String> {
    val first = Instant.ofEpochMilli(start).atZone(zone)
    val last = Instant.ofEpochMilli(end).atZone(zone)
    val format = if (first.offset == last.offset) clock else zonedClock
    return List(5) { i -> format.format(Instant.ofEpochMilli(start + (end - start) * i / 4).atZone(zone)) }
}

@Composable
private fun HistoryHeading(title: String, reading: String, color: Color) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, Modifier.alignByBaseline().padding(end = 8.dp), style = MaterialTheme.typography.titleMedium)
        Text(reading, Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/** Mark the selected time on every track, leaving room for a centered symbol when present. */
internal fun DrawScope.drawHistoryGuide(x: Float, color: Color, ringRadius: Float = 0f) {
    val top = Offset(x, 0f)
    val bottom = Offset(x, size.height)
    val width = 1.dp.toPx()
    if (ringRadius <= 0f) {
        drawLine(color, top, bottom, width)
        return
    }
    drawLine(color, top, Offset(x, center.y - ringRadius), width)
    drawLine(color, Offset(x, center.y + ringRadius), bottom, width)
    drawCircle(color, ringRadius, Offset(x, center.y), style = Stroke(1.5.dp.toPx()))
}

@Composable
internal fun MetarHistoryCharts(
    observations: List<Metar>, start: Long, end: Long, selected: Metar, details: StationDetails?,
    zone: ZoneId, onSelect: (Metar) -> Unit,
) {
    if (observations.isEmpty()) return
    val plot = remember(observations, start, end, details) { HistoryPlot(observations, start, end, details) }
    val index = observations.indexOfFirst { it.historyKey == selected.historyKey }
    if (index < 0) return
    val dark = isSystemInDarkTheme()
    val colors = plot.categories.map { it.contentColor(dark) }
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val guide = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall
    val tracks = listOf(plot.category, plot.ceiling, plot.visibility)
    val labels = tracks.flatMap { it.labels }.associateWith { measurer.measure(it, labelStyle) }
    val time = Instant.ofEpochMilli(selected.observationTime).atZone(zone)
    val ticks = remember(start, end, zone) { historyTicks(start, end, zone) }.map { measurer.measure(it, labelStyle) }
    val lineHeight = labels.values.maxOf { it.size.height }
    val rowHeight = with(LocalDensity.current) { (lineHeight.toDp() + 2.dp).coerceAtLeast(18.dp) }
    val left = labels.values.maxOf { it.size.width } + with(LocalDensity.current) { 12.dp.toPx() }
    val windLabels = plot.wind.symbols.mapNotNull { it?.label }.distinct().associateWith { measurer.measure(it, labelStyle) }
    val right = with(LocalDensity.current) {
        maxOf(16.dp.toPx(), (windLabels.values.maxOfOrNull { it.size.width } ?: 0) / 2f + 5.dp.toPx())
    }

    ReportCard(Modifier.semantics(mergeDescendants = true) {
        customActions = buildList {
            if (index > 0) add(CustomAccessibilityAction("Previous observation") {
                onSelect(observations[index - 1])
                true
            })
            if (index < observations.lastIndex) add(CustomAccessibilityAction("Next observation") {
                onSelect(observations[index + 1])
                true
            })
        }
    }) {
        for (track in tracks) {
            val title = when (track) {
                plot.category -> "Flight category"
                plot.ceiling -> "Ceiling (ft AGL)"
                else -> "Visibility (SM)"
            }
            val reading = when (track) {
                plot.category -> "${zonedClock.format(time)} · ${plot.categories[index].label}"
                plot.ceiling -> selected.historyCeiling
                else -> selected.historyVisibility
            }
            HistoryHeading(title, reading, if (track == plot.category) colors[index] else ink)
            if (track.labels.isEmpty()) continue
            val height = (rowHeight * track.labels.size).coerceAtLeast(48.dp)
            Canvas(
                Modifier.fillMaxWidth().height(height).pointerInput(track, left, right, onSelect) {
                    detectTapGestures { tap ->
                        val width = size.width - left - right
                        if (width > 0 && tap.x >= left - 8.dp.toPx()) {
                            val row = tap.y * track.labels.size / size.height - 0.5f
                            plot.nearest((tap.x - left) / width, track, row)?.let { onSelect(observations[it]) }
                        }
                    }
                },
            ) {
                val width = size.width - left - right
                if (width <= 0f) return@Canvas
                val step = size.height / track.labels.size
                fun x(i: Int) = left + width * plot.positions[i]
                fun y(row: Float) = step * (row + 0.5f)
                for ((val i = index, val text = value) in track.labels.withIndex()) {
                    val label = labels.getValue(text)
                    val center = y(i.toFloat())
                    drawText(label, ink, Offset(left - label.size.width - 12.dp.toPx(), center - label.size.height / 2f))
                    drawLine(grid, Offset(left, center), Offset(left + width, center), 1.dp.toPx())
                }
                drawHistoryGuide(x(index), guide)

                // Use discrete observations, never interpolate across a reporting gap.
                for ((val i = index, val row = value) in track.rows.withIndex()) {
                    if (row == null) continue
                    val center = Offset(x(i), y(row))
                    val color = colors[i]
                    if (track.hasStem(row)) {
                        val base = Offset(center.x, y(track.labels.lastIndex.toFloat()))
                        drawLine(color.copy(alpha = 0.45f), center, base, 2.dp.toPx())
                    }
                    drawCircle(color, 3.dp.toPx(), center)
                }
                track.rows[index]?.let {
                    val center = Offset(x(index), y(it))
                    drawCircle(colors[index], 4.dp.toPx(), center)
                    drawCircle(guide, 7.dp.toPx(), center, style = Stroke(2.dp.toPx()))
                }
            }
        }
        HistoryHeading("Wind", plot.wind.symbols[index]?.reading ?: unavailable.text, ink)
        if (plot.wind.symbols.any { it != null }) {
            HistoryWindBarbs(plot.wind, index, left, right, windLabels, colors) { onSelect(observations[it]) }
        }
        Canvas(Modifier.fillMaxWidth().height(rowHeight)) {
            val width = size.width - left - right
            val minimum = ticks.maxOf { it.size.width } + 8.dp.toPx()
            val stride = when {
                width >= minimum * 5 -> 1
                width >= minimum * 3 -> 2
                else -> 4
            }
            for (i in ticks.indices step stride) {
                val layout = ticks[i]
                val x = left + width * i / ticks.lastIndex - layout.size.width / 2f
                drawText(layout, ink, Offset(x.coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f)), 0f))
            }
        }
    }
}
