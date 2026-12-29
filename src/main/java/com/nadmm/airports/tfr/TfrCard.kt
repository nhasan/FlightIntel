/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.notams.NotamChange
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.NoticeChangeBadge
import com.nadmm.airports.ui.NoticePreviewIndicator
import com.nadmm.airports.ui.screenSideInsets
import com.nadmm.airports.utils.TimeUtils
import java.time.ZoneId

@Composable
internal fun TfrPreviewBanner(activity: ActivityBase, at: Long, onNow: (() -> Unit)? = null) {
    val zone = if (activity.prefShowLocalTime) ZoneId.systemDefault() else ZoneId.of("UTC")
    NoticePreviewIndicator(previewLabel(at, zone), onNow)
}

@Composable
internal fun TfrCacheWarning(activity: ActivityBase, cachedAt: Long, loading: Boolean, retry: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.errorContainer, contentColor = colors.onErrorContainer) {
        InlineFeedback(
            stringResource(R.string.tfr_cached_warning, TimeUtils.formatDateTimeYear(activity, cachedAt)),
            Modifier.windowInsetsPadding(screenSideInsets).padding(start = 12.dp, end = 4.dp),
            color = colors.onErrorContainer, enabled = !loading, onAction = retry,
        )
    }
}

@Composable
internal fun TfrCard(activity: ActivityBase, row: TfrRow, now: Long, highlighted: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val background = if (highlighted) colors.primary.copy(alpha = 0.09f).compositeOver(colors.surfaceContainer)
        else colors.surfaceContainer
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = background, contentColor = colors.onSurface),
        border = if (highlighted) BorderStroke(1.dp, colors.primary) else null,
    ) {
        TfrSummary(activity, row, now, Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
    }
}

/** On the map only the shapes at the tapped point contribute to altitude and timing. */
@Composable
internal fun TfrSummary(
    activity: ActivityBase, row: TfrRow, now: Long, modifier: Modifier = Modifier, hit: TfrHit? = null,
) {
    val tfr = row.tfr
    val schedules = hit?.schedules ?: row.schedules
    val scopedShapes = hit?.shapes ?: row.airportShapes
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (hit?.isPartial == true) {
            val areas = hit.shapes.linkedAreas().joinToString(", ") { it.label }
            Text(if (areas.isEmpty()) "At selected point" else "At selected point · $areas",
                style = typography.labelLarge, color = colors.onSurfaceVariant)
        }
        TfrHeader(tfr, schedules.timingAt(now), now, compact = true, change = row.change, distance = row.distance)
        Column {
            val only = schedules.singleOrNull()
            val period = if (only != null && scopedShapes != null) {
                TfrAreaFormat.period(activity, only.start.takeUnless { it == Long.MIN_VALUE }, only.end)
            } else tfr.formatTimeRange(activity)
            Text(period, style = typography.bodyMedium)
            schedules.label(activity, now)?.let { Text(it, style = typography.bodyMedium) }
            val altitude = scopedShapes?.singleOrNull()?.let {
                TfrAreaFormat.formatAltitudeRange(it.minAltitude, it.maxAltitude)
            }
            Text(altitude ?: tfr.formatAltitudeRange(), style = typography.bodyMedium)
        }
    }
}

@Composable
internal fun StatusBadge(status: TfrStatus, compact: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val [background, foreground] = when (status) {
        TfrStatus.ACTIVE -> colors.errorContainer to colors.onErrorContainer
        TfrStatus.UPCOMING -> colors.tertiaryContainer to colors.onTertiaryContainer
        TfrStatus.CHECK, TfrStatus.EXPIRED -> colors.surfaceVariant to colors.onSurfaceVariant
    }
    Badge(status.label, background, foreground, compact)
}

@Composable
internal fun CountdownBadge(timing: TfrTiming, now: Long, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    timing.countdown(now)?.let { Badge(it, colors.primaryContainer, colors.onPrimaryContainer, compact) }
}

@Composable
private fun Badge(text: String, background: Color, foreground: Color, compact: Boolean) {
    Surface(color = background, contentColor = foreground, shape = MaterialTheme.shapes.small) {
        Text(text,
            Modifier.padding(horizontal = if (compact) 5.dp else 8.dp, vertical = if (compact) 2.dp else 4.dp),
            style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun TfrHeader(
    tfr: Tfr, timing: TfrTiming, now: Long, compact: Boolean = false, change: NotamChange? = null,
    distance: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        tfr.notamId?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = if (compact) typography.titleMedium else typography.titleLarge)
        }
        NoticeChangeBadge(change, compact)
        StatusBadge(timing.status, compact)
        tfr.type?.takeIf { it.isNotBlank() }?.let {
            Badge(it, colors.secondaryContainer, colors.onSecondaryContainer, compact)
        }
        CountdownBadge(timing, now, compact)
    }
    val name = tfr.displayName
    val location = tfr.formatLocation()
    if (name != null || location.isNotBlank() || distance != null) {
        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 2.dp)) {
            if (name != null) Text(name, style = if (compact) typography.titleSmall else typography.titleMedium)
            if (location.isNotBlank() || distance != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.Start),
                ) {
                    if (location.isNotBlank()) {
                        Text(location, Modifier.weight(1f, fill = distance != null),
                            style = typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                    if (distance != null) Text(distance, style = typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}
