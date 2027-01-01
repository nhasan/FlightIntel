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

package com.nadmm.airports.afd

import android.database.Cursor
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.ui.TextBadge
import com.nadmm.airports.ui.screenContentPadding
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.screenSideInsets
import com.nadmm.airports.utils.DataUtils

@Composable
internal fun AirportName(airport: AirportListDataModel, modifier: Modifier = Modifier, compact: Boolean = false) {
    val style = MaterialTheme.typography.titleMedium
    val title = if (compact) style else style.copy(fontSize = style.fontSize * 1.125f)
    Row(
        modifier.semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AirportIdentifier(airport, Modifier.alignByBaseline(), style = title)
        Text(airport.name, Modifier.alignByBaseline(), style = title)
    }
}

/** One fixed airport heading, outside the pager and the scrolling detail pages. */
@Composable
internal fun AirportSubscreen(overview: AirportOverview?, content: @Composable ColumnScope.(Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(screenInsets)) {
        val width = maxWidth
        Column(Modifier.fillMaxSize()) {
            overview?.let { AirportSubscreenHeader(it) }
            content(width)
        }
    }
}

@Composable
internal fun AirportSubscreenHeader(overview: AirportOverview, showUseBadges: Boolean = false) {
    val warning = overview.headerWarning(liveTimeMillis())
    val hasBadge = showUseBadges && (overview.showMilitaryBadge || overview.showJointUseBadge)
    Column(
        Modifier.fillMaxWidth().windowInsetsPadding(screenSideInsets)
            .padding(screenContentPadding(top = 4.dp, bottom = if (hasBadge) 4.dp else 8.dp)),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            AirportName(overview.airport, compact = true)
            if (hasBadge) AirportUseBadges(overview)
        }
        if (warning.isNotEmpty()) {
            Text(warning, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun AirportUseBadges(overview: AirportOverview) {
    val colors = MaterialTheme.colorScheme
    if (overview.showMilitaryBadge) {
        val dark = isSystemInDarkTheme()
        TextBadge(
            "Military",
            containerColor = if (dark) colors.errorContainer else colors.error,
            contentColor = if (dark) colors.onErrorContainer else colors.onError,
            verticalInset = 0.dp,
        )
    }
    if (overview.showJointUseBadge) {
        TextBadge("Joint use", colors.primaryContainer, colors.onPrimaryContainer, verticalInset = 0.dp)
    }
}

internal fun AirportOverview.headerWarning(now: Long): String = buildList {
    if (!airport.operational) add(DataUtils.decodeStatus(airport.status))
    if (cycleEnd != null && now >= cycleEnd) add("Airport data expired")
}.joinToString(" · ")

/** Restored child screens read the same airport identity without loading the parent's landing areas. */
internal fun Cursor.airportSummary(
    airport: AirportListDataModel = AirportRowReader(this).read(),
    runways: List<LandingArea> = emptyList(),
    helipads: List<LandingArea> = emptyList(),
): AirportOverview {
    fun text(column: String) = getString(getColumnIndexOrThrow(column)).orEmpty().trim()
    return AirportOverview(
        airport, text(Airports.PATTERN_ALTITUDE_AGL).toIntOrNull(),
        airportCycleEnd(text(Airports.EFFECTIVE_DATE)), runways, helipads,
        ownershipType = text(Airports.OWNERSHIP_TYPE), jointUseCode = text(Airports.CIVIL_MILITARY_JOINT_USE),
    )
}
