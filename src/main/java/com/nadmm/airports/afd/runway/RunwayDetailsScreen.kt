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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportDataFooter
import com.nadmm.airports.afd.SectionHeading
import com.nadmm.airports.afd.SectionPair
import com.nadmm.airports.ui.FavoriteButton
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.utils.UiUtils
import com.nadmm.airports.wx.metar.StationReport
import com.nadmm.airports.wx.utils.observationAge

@Composable
internal fun RunwayDetailsScreen(
    data: RunwayDetails, favorite: Boolean, report: StationReport?, localTime: Boolean,
    setFavorite: (Boolean) -> Unit, map: (String) -> Unit, openIls: (RunwayEnd) -> Unit,
) {
    val now = liveTimeMillis()
    val wind = data.wind(report, now)
    val expired = data.field.overview.cycleEnd?.let { now >= it } == true
    val ends = data.ends
    val pad = data.area.helipad
    val basics = remember(ends) { ends.endTable() }
    val aids = remember(ends) { ends.aidsTable() }
    val distances = remember(ends) { ends.distancesTable() }
    val obstructions = remember(ends) { ends.filter { it.obstruction != null } }
    var help by rememberSaveable(data.area.id) { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets)) {
        val start = dimensionResource(R.dimen.padding_left)
        val end = dimensionResource(R.dimen.padding_right)
        // The pair needs a 16 dp gutter and 16 dp on both sides inside each card.
        val wide = booleanResource(R.bool.facility_wide_layout) &&
            maxWidth - start - end >= (comparisonWidth() + 32.dp) * 2 + 16.dp
        LazyColumn(
            Modifier.fillMaxSize().nestedScroll(rememberNestedScrollInteropConnection()),
            contentPadding = PaddingValues(start = start, end = end, bottom = 16.dp),
        ) {
            item("overview") {
                val paired = wide && wind != null
                SectionPair(paired, first = {
                    if (paired) SectionHeading("Surface and dimensions")
                    Overview(data, favorite, expired, setFavorite, map)
                }) {
                    if (wind != null) {
                        SectionHeading("Wind components") {
                            Text(
                                "${wind.station} · ${observationAge(wind.observedAt, now)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val gust = wind.gust?.takeIf { it > wind.speed }?.let { "G$it" }.orEmpty()
                        ComparisonCard(
                            remember(wind, ends) { wind.components(ends) },
                            header = "${wind.magneticDirection.headingText()} M ${wind.speed}$gust\u00a0kt",
                        )
                    }
                }
            }
            if (!pad) {
                item("ends") {
                    SectionPair(wide && basics.rows.isNotEmpty() && aids.rows.isNotEmpty(), first = {
                        if (basics.rows.isNotEmpty()) {
                            SectionHeading("Runway ends")
                            ComparisonCard(basics)
                        }
                    }) {
                        if (aids.rows.isNotEmpty()) {
                            SectionHeading("Approach aids and lighting")
                            ComparisonCard(
                                aids, descriptions = remember(ends) { ends.approachDescriptions() }, openIls = openIls,
                            )
                        }
                    }
                }
                item("distances") {
                    val showDistances = distances.rows.isNotEmpty()
                    SectionPair(wide && showDistances && obstructions.isNotEmpty(), first = {
                        if (showDistances) {
                            SectionHeading(ends.distanceHeading()) {
                                IconButton(onClick = { help = true }) {
                                    Icon(painterResource(R.drawable.ic_outline_info_24), "Explain runway distances")
                                }
                            }
                            ComparisonCard(distances)
                        }
                    }) {
                        if (obstructions.isNotEmpty()) Obstructions(obstructions)
                    }
                }
            }
            if (data.remarks.isNotEmpty()) item("remarks") { Remarks(data.remarks) }
            item("dates") { AirportDataFooter(data.field.overview, localTime) }
        }
    }
    if (help) DistanceHelp { help = false }
}

@Composable
private fun Overview(
    data: RunwayDetails, favorite: Boolean, expired: Boolean, setFavorite: (Boolean) -> Unit, map: (String) -> Unit,
) {
    val overview = data.field.overview
    val airport = overview.airport
    val area = data.area
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painterResource(UiUtils.runwayDrawable(area.id, area.length)), null,
                            Modifier.size(26.dp).rotate(area.magneticHeading?.toFloat() ?: 0f), tint = colors.onSurfaceVariant,
                        )
                        Text(area.id, style = type.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(area.dimensions, style = type.titleMedium)
                }
                if (area.surface.isNotEmpty()) {
                    Text(area.surface, Modifier.padding(top = 3.dp), style = type.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
            FavoriteButton(airport.code, favorite, setFavorite)
            overview.mapUri?.let { uri ->
                IconButton(onClick = { map(uri) }) {
                    Icon(painterResource(R.drawable.ic_outline_map_24), "Show ${airport.code} on map", tint = colors.onSurfaceVariant)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            if (!airport.operational) {
                Text(DataUtils.decodeStatus(airport.status), style = type.labelLarge, color = colors.error)
            }
            if (expired) Text("Airport data expired", style = type.labelLarge, color = colors.error)
            val pad = data.ends.firstOrNull()?.takeIf { area.helipad }
            RunwayFact("Elevation", pad?.elevation?.let(FormatUtils::formatFeetMsl))
            RunwayFact("Surface treatment", data.treatment)
            RunwayFact("Markings", pad?.markings)
            RunwayFact("Marking condition", pad?.condition)
            RunwayFact("Edge lights", data.edgeLights)
            RunwayFact("Traffic pattern", pad?.traffic)
        }
    }
}

@Composable
private fun Obstructions(ends: List<RunwayEnd>) {
    SectionHeading("Obstructions")
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        for ([index, end] in ends.withIndex()) {
            val obj = end.obstruction ?: continue
            if (index > 0) TableDivider()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                GroupTitle("Runway ${end.id}")
                RunwayFact("Object", obj.name)
                RunwayFact("Height", obj.height?.feet())
                RunwayFact("Distance from runway end", obj.distance?.feet())
                RunwayFact("Offset", obj.offset)
                RunwayFact("Marking and lighting", obj.lighting)
                RunwayFact("Clearance slope", obj.slope?.let { "$it:1" })
            }
        }
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun Remarks(groups: Map<String, List<String>>) {
    SectionHeading("Remarks")
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        groups.entries.forEachIndexed { index, entry ->
            if (index > 0) TableDivider()
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GroupTitle(entry.key)
                for (remark in entry.value) Text(remark, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DistanceHelp(dismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
        ) {
            Text(
                "Runway distances and heights", Modifier.padding(bottom = 10.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            RunwayFact("TORA", "Takeoff run available")
            RunwayFact("TODA", "Takeoff distance available")
            RunwayFact("ASDA", "Accelerate-stop distance available")
            RunwayFact("LDA", "Landing distance available")
            TableDivider()
            RunwayFact("TCH", "Threshold crossing height")
            RunwayFact("TDZ", "Touchdown zone")
            RunwayFact("LAHSO", "Land and hold short operations")
        }
    }
}
