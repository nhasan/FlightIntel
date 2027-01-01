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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nadmm.airports.afd.communications.ContactRows

@Composable
internal fun AirportServicesContent(services: AirportServices, wide: Boolean, actions: AirportOverviewActions) {
    if (wide) {
        DividedColumns {
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) { FieldServices(services) }
                Column(Modifier.weight(1f)) { AgencyServices(services, actions) }
            }
        }
    } else {
        FieldServices(services)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AgencyServices(services, actions)
    }
}

@Composable
private fun FieldServices(services: AirportServices) {
    Facts(services.facilities)
    if (services.additional.isEmpty()) return
    AirportInfoHeading("Additional services")
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (label in services.additional) {
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Text(label, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun AgencyServices(services: AirportServices, actions: AirportOverviewActions) {
    val line = MaterialTheme.colorScheme.outlineVariant
    if (services.hasFaa) {
        Column(Modifier.padding(bottom = 6.dp)) {
            AirportInfoHeading("FAA services")
            FactRow("FAA region", services.region)
            for (center in services.centers) FactRow(center.label, center.value)
            if (services.notamFacility.isNotBlank()) {
                ListItem(
                    onClick = actions.notams,
                    modifier = Modifier.heightIn(min = 48.dp).semantics {
                        role = Role.Button
                        onClick(label = "Open airport NOTAMs", action = null)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    contentPadding = AirportRowPadding,
                    verticalAlignment = Alignment.CenterVertically,
                    trailingContent = { Chevron() },
                ) { FactLabelAndValue("NOTAM facility", services.notamFacility) }
            }
            FactRow("NOTAM D available", services.notamD)
        }
        HorizontalDivider(color = line)
    }
    if (services.station.isNotBlank() || services.phones.isNotEmpty()) {
        AirportInfoHeading("Flight service")
        FactRow("Station", services.station)
        // Only the phone role is beside the number here, so it fits in a narrower column.
        if (services.phones.isNotEmpty()) ContactRows(services.phones, actions.dial, minInlineWidth = 280.dp)
        HorizontalDivider(color = line)
    }
    LinkRow(AirportLink("All contacts", AirportDetailPage.CONTACTS), actions.open)
}
