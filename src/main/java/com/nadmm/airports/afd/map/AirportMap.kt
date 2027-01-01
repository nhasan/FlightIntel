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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.ui.map.CTAF_MARK
import com.nadmm.airports.ui.map.FacilityMap
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.LegendSymbol
import com.nadmm.airports.ui.map.MapOrigin
import com.nadmm.airports.ui.map.drawCtafMarker
import com.nadmm.airports.ui.map.rememberSectionalPainter
import com.nadmm.airports.ui.screenInsets

@Composable
internal fun AirportMap(
    state: FacilityMapState, origin: MapOrigin?, originId: String?, rows: List<AirportListDataModel>,
    sheetSize: IntSize,
) {
    val markers = remember(rows) { airportMarkers(rows) }
    if (markers.isEmpty()) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(screenInsets), contentAlignment = Alignment.Center) {
            Text("No airport coordinates available.")
        }
        return
    }
    FacilityMap(
        state, origin, originId, markers, rememberSectionalPainter(AirportSymbolRenderer),
        fitFavorites = "Fit all favorite airports", legendLabel = "Airport symbols",
        legend = { AirportLegend() }, sheetSize = sheetSize,
    )
}

@Composable
private fun AirportLegend() {
    @Composable
    fun Symbol(label: String, icon: AirportSymbol, tower: String = "N") {
        LegendSymbol(label) {
            val offsetY = (icon.symbolAscent - icon.symbolRadius) / 2 * density
            translate(center.x, center.y + offsetY) {
                scale(density, Offset.Zero) { AirportSymbolRenderer.draw(this, tower, icon) }
            }
        }
    }

    @Composable
    fun Key(mark: String, meaning: String) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (mark == CTAF_MARK) {
                Canvas(Modifier.size(40.dp, 20.dp)) {
                    val center = Offset(size.height / 2, size.height / 2)
                    drawCtafMarker(Rect(center, 8.dp.toPx()), AirportSymbolRenderer.labelColors.nonTowered)
                }
            } else {
                Text(mark, Modifier.width(40.dp), style = MaterialTheme.typography.titleSmall)
            }
            Text(meaning)
        }
    }

    fun bar(heading: Int, halfLength: Float) = RunwayStroke(runwayDirection(heading), Offset.Zero, halfLength)

    val paved = AirportSymbol(AirportShape.HARD, listOf(bar(135, 5.8f)))
    val open = AirportSymbol(AirportShape.OPEN)
    Symbol("Towered airport", paved, "Y")
    Symbol("Non-towered airport", paved)
    Symbol("Tower status unknown", paved, "")
    Symbol("Foreign airport outside a U.S. flight information region", AirportSymbol(AirportShape.FOREIGN))
    Text("Runways and facilities", style = MaterialTheme.typography.titleSmall)
    Symbol(
        "Hard runway of 8,070 ft or more, or at least three plotted runways",
        AirportSymbol(AirportShape.DIAGRAM, listOf(bar(0, 8.5f), bar(65, 7f))),
        "Y",
    )
    Symbol(
        "Hard runway of 1,500–8,069 ft with up to two plotted runways",
        paved.copy(runways = paved.runways + bar(30, 5f)),
    )
    Text(
        "White lines show relative runway lengths. Very short or wide layouts are resized to fit. " +
            "Parallel runways use uniform spacing and the longest runway’s direction in each group. " +
            "Without coordinates, positions are schematic. Paved fields omit grass strips.",
    )
    Symbol("Soft, short or unknown runway", open)
    Symbol("Military or joint use with soft or short runways", AirportSymbol(AirportShape.MILITARY))
    Symbol("Fuel listed. Check availability even when ticks are absent.", paved.copy(fuel = true))
    Symbol(
        "Beacon from sunset to sunrise. The star replaces the top fuel tick.",
        paved.copy(beacon = true, fuel = true),
        "Y",
    )
    Symbol("Seaplane base", AirportSymbol(AirportShape.SEAPLANE))
    Symbol("Seaplane base with fuel listed", AirportSymbol(AirportShape.SEAPLANE, fuel = true))
    Symbol("Land and water runways", open.copy(waterway = true))
    Symbol("Heliport", AirportSymbol(AirportShape.HELIPORT))
    Symbol("Ultralight flight park", AirportSymbol(AirportShape.ULTRALIGHT))
    Symbol("Private use with soft or short runways", AirportSymbol(AirportShape.PRIVATE))
    Symbol("Closed facility", AirportSymbol(AirportShape.CLOSED))
    Text("Reading a field label", style = MaterialTheme.typography.titleSmall)
    Text("Map labels use the FAA identifier. The airport card shows the ICAO identifier when available.")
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
        Key(CTAF_MARK, "CTAF. An unmarked advisory frequency is UNICOM.")
        Key("ATIS", "ATIS and D-ATIS frequencies in MHz.")
        Key("RP", "Right-traffic runway ends")
        Key("Pvt", "Private use")
    }
    Text("Tap a label for the published length. For overlapping symbols, close the card and tap again to see the next airport.")
    Text("Verify with current charts and the Chart Supplement.")
}
