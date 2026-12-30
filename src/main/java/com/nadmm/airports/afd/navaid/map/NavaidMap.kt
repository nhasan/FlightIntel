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

package com.nadmm.airports.afd.navaid.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.unit.dp
import com.nadmm.airports.afd.navaid.Navaid
import com.nadmm.airports.afd.navaid.NavaidCard
import com.nadmm.airports.afd.navaid.NearbyNavaids
import com.nadmm.airports.ui.map.FacilityMap
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.rememberSectionalPainter

@Composable
internal fun NavaidMap(data: NearbyNavaids, state: FacilityMapState, active: Boolean, open: (Navaid) -> Unit) {
    val markers = remember(data) { navaidMarkers(data.rows) }
    val code = data.overview.airport.code
    FacilityMap(
        state, data.origin, code, markers, active, rememberSectionalPainter(NavaidSymbolRenderer),
        fitFavorites = "Fit all navaids", legendLabel = "Navaid symbols",
        legend = { NavaidLegend(code, data.origin.radiusNm, it) },
    ) { marker ->
        NavaidCard(marker.navaid, wide = false, popup = true) { open(marker.navaid) }
    }
}

@Composable
private fun NavaidLegend(code: String, radius: Int, dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss, title = { Text("Navaid symbols") },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("The center dot marks $code. The dashed circle shows the $radius NM search radius.")
                for (kind in NavaidSymbol.entries) {
                    if (kind == NavaidSymbol.OTHER) continue
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        NavaidIcon(kind)
                        Text(kind.label)
                    }
                }
                Text("Reading a label", style = MaterialTheme.typography.titleSmall)
                Text("Zoom in for frequency or channel, name and Morse code. NDB frequencies are in kHz. Other frequencies are in MHz.")
                Text("Tap overlapping symbols again to cycle through facilities.")
                Text("Check current charts, the Chart Supplement and NOTAMs for limitations.")
            }
        },
    )
}
