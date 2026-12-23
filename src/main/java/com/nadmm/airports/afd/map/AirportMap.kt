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

package com.nadmm.airports.afd.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.map.FacilityMap
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapOrigin

@Composable
internal fun AirportMap(
    state: FacilityMapState, origin: MapOrigin?, originId: String?, rows: List<AirportListDataModel>,
    active: Boolean, popup: @Composable (AirportListDataModel) -> Unit,
) {
    val markers = remember(rows) { airportMarkers(rows) }
    if (markers.isEmpty()) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets), contentAlignment = Alignment.Center) {
            Text("No airport coordinates available.")
        }
        return
    }
    FacilityMap(
        state, origin, originId, markers, active, ::AirportPainter,
        fitFavorites = "Fit all favorite airports", legendLabel = "Airport symbols",
        legend = { AirportLegend(origin != null, it) },
    ) { popup(it.airport) }
}

@Composable
private fun AirportLegend(nearby: Boolean, dismiss: () -> Unit) {
    val context = LocalContext.current
    val painter = remember(context) { AirportPainter(context) }

    @Composable
    fun Symbol(label: String, tower: String, heading: Int? = null, helipad: Boolean = false, closed: Boolean = false) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Canvas(Modifier.size(26.dp)) {
                val scale = density
                drawContext.canvas.nativeCanvas.withTranslation(center.x, center.y) {
                    withScale(scale, scale) { painter.symbol(this, tower, heading, helipad, closed) }
                }
            }
            Text(label)
        }
    }

    @Composable
    fun Key(mark: String, meaning: String) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(mark, Modifier.width(40.dp), style = MaterialTheme.typography.titleSmall)
            Text(meaning)
        }
    }

    AlertDialog(
        onDismissRequest = dismiss, title = { Text("Airport symbols") },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Symbol("Towered airport", "Y", 135)
                Symbol("Non-towered airport", "N", 35)
                Symbol("Heliport", "N", helipad = true)
                Symbol("Closed facility", "N", closed = true)
                Text("The white bar follows the longest runway’s true heading when known.")
                if (nearby) Text("The dashed circle marks the search radius.")
                Text("Reading a field label", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("285  *L  72", style = MaterialTheme.typography.titleMedium)
                    Key("285", "Field elevation in feet MSL")
                    Key("*L", "Runway lights listed. Check hours and limitations.")
                    Key("72", "Longest runway in hundreds of feet, about 7,200 ft here")
                    Key("L", "Lights from sunset to sunrise")
                    Key("–", "Unavailable or unknown")
                }
                Text("Zoom in for more detail", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Key("CT", "Tower frequency. ★ indicates a part-time tower.")
                    Key("Ⓒ", "CTAF. An unmarked advisory frequency is UNICOM.")
                    Key("RP", "Right-traffic runway ends")
                    Key("Pvt", "Private use")
                }
                Text("Tap a label for the published length. Tap overlapping symbols again to cycle through airports.")
                Text("Verify with current charts and the Chart Supplement.")
            }
        },
    )
}
