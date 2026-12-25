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
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.ui.composeView
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.fragmentSideInsets
import com.nadmm.airports.ui.liveTimeMillis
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
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets)) {
        val width = maxWidth
        Column(Modifier.fillMaxSize()) {
            overview?.let { AirportSubscreenHeader(it) }
            content(width)
        }
    }
}

@Composable
internal fun AirportSubscreenHeader(overview: AirportOverview) {
    val warning = overview.headerWarning(liveTimeMillis())
    Column(
        Modifier.fillMaxWidth().windowInsetsPadding(fragmentSideInsets).padding(
            start = dimensionResource(R.dimen.padding_left), end = dimensionResource(R.dimen.padding_right),
            top = 4.dp, bottom = 8.dp,
        ),
    ) {
        AirportName(overview.airport, compact = true)
        if (warning.isNotEmpty()) {
            Text(warning, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
        }
    }
}

internal fun AirportOverview.headerWarning(now: Long): String = buildList {
    if (!airport.operational) add(DataUtils.decodeStatus(airport.status))
    if (cycleEnd != null && now >= cycleEnd) add("Airport data expired")
}.joinToString(" · ")

/** Read just the airport record without loading the parent screen's runways or weather stations. */
internal fun Cursor.airportSummary(): AirportOverview {
    fun text(column: String) = getString(getColumnIndexOrThrow(column)).orEmpty().trim()
    return AirportOverview(
        AirportRowReader(this).read(), text(Airports.PATTERN_ALTITUDE_AGL).toIntOrNull(),
        airportCycleEnd(text(Airports.EFFECTIVE_DATE)), emptyList(), emptyList(),
    )
}

/** Keep the same heading above the scroll view on the remaining view-based pages. */
internal fun FragmentBase.airportContentView(content: View): View = LinearLayout(requireContext()).apply {
    orientation = LinearLayout.VERTICAL
    addView(ComposeView(context).apply { id = R.id.airport_header }, MATCH_PARENT, WRAP_CONTENT)
    addView(activityBase.createContentView(content), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
}

internal fun FragmentBase.showAirportTitle(row: Cursor) {
    val overview = row.airportSummary()
    composeView(requireView().findViewById(R.id.airport_header)) { AirportSubscreenHeader(overview) }
    activityBase.showFaddsEffectiveDate(row)
}
