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

package com.nadmm.airports.wx.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.wx.FlightCategory
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.SkyCondition
import com.nadmm.airports.wx.WeatherRow
import com.nadmm.airports.wx.WeatherStation
import com.nadmm.airports.wx.WxSymbol
import com.nadmm.airports.wx.metar.Metar
import com.nadmm.airports.wx.metar.StationReport
import com.nadmm.airports.wx.utils.WxUtils

@Composable
internal fun StationPlotLegend(airportId: String?, dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss, title = { Text("Station plots") },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Zoom in for detail. Tap a station for its report.")
                if (airportId != null) Text("The dashed circle shows the search radius around $airportId.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (category in FlightCategory.entries) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(painterResource(R.drawable.ovc), null, Modifier.size(12.dp),
                                tint = Color(WxUtils.getFlightCategoryColor(category.name)))
                            Text(category.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                ExamplePlot()
                Text("The center shows sky cover. The barb points into the wind relative to true north.")
                Text("Half barb 5 kt · Full barb 10 kt · Flag 50 kt\nA ring means calm or variable wind.")
                Text("Left, top to bottom", style = MaterialTheme.typography.titleSmall)
                Text("Temperature (°F), visibility (SM) and present weather, then dew point (°F).")
                Text("Right, top to bottom", style = MaterialTheme.typography.titleSmall)
                Text("Altimeter (992 = 29.92 inHg), ceiling (015 = 1,500 ft AGL), then station ID.")
                Text("!  Stale, over 3 hours old\nS  Saved report\n–  No report available")
            }
        },
    )
}

@Composable
private fun ExamplePlot() {
    val example = remember {
        val station = WeatherStation("KABC", "", "", "", null, "", "", 0f)
        val report = Metar(
            flightCategory = "MVFR", windDirDegrees = 360, windSpeedKnots = 15, visibilitySM = 5f,
            tempCelsius = 12f, dewpointCelsius = 10f, altimeterHg = 29.92f,
            skyConditions = mutableListOf(SkyCondition.of("BKN", 1500)),
            wxList = mutableListOf(WxSymbol("-RA", description = "Light rain")),
        )
        val row = WeatherRow(station, StationReport(report, ReportStatus.AVAILABLE))
        PlotMarker(StationPlot(row, 0)).apply { detail = PlotDetail.FULL }
    }
    val renderer = rememberStationPlotRenderer(setOfNotNull(example.plot.sky, example.plot.weather), EXAMPLE_SCALE)
    Surface(shape = MaterialTheme.shapes.medium, color = Color.White) {
        Canvas(Modifier.fillMaxWidth().height(104.dp)) {
            val factor = density * EXAMPLE_SCALE
            val centerY = center.y + 8.dp.toPx()
            withTransform({
                translate(center.x, centerY)
                scale(factor, factor, Offset.Zero)
            }) { renderer.draw(this, example) }
        }
    }
}

private const val EXAMPLE_SCALE = 1.3f
