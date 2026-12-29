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

package com.nadmm.airports.tfr

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.afd.AirportDetailsViewModel
import com.nadmm.airports.afd.AirportPageLayout
import com.nadmm.airports.afd.AirportProgress
import com.nadmm.airports.afd.AirportRoute
import com.nadmm.airports.afd.AirportStatus
import com.nadmm.airports.afd.airportResult
import com.nadmm.airports.ui.FlightPreview

internal fun nearbyTfrSwitch(site: String, map: Boolean, preview: FlightPreview?) = AirportRoute.SwitchAirport(
    site, AirportRoute.NearbyTfrs(map, preview?.instant?.toEpochMilli(), preview?.presetHours),
)

/** The picker and a restored detail can precede the first full airport lookup.
 * Resolve just the identity in that case. Never turn missing coordinates into a nationwide query. */
@Composable
internal fun ActivityBase.AirportTfrPage(
    model: TfrListViewModel, airport: AirportDetailsViewModel, page: AirportRoute.Page, localTime: Boolean,
    back: () -> Unit, open: (AirportRoute) -> Unit,
) {
    val facility = airportResult(model.facility)
    val field = airport.current?.overview?.airport ?: facility.data
    fun resolve() = model.facility.load(Unit, airport.catalog.revision, airport.catalog::identity)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (field == null) resolve()
    }
    val target = remember(field) { field?.fixedOrigin()?.let(::TfrAirport) }
    val id = (page as? AirportRoute.TfrDetails)?.id
    val initialMap = (page as? AirportRoute.NearbyTfrs)?.map == true
    fun switch(map: Boolean, preview: FlightPreview?) = open(nearbyTfrSwitch(airport.catalog.site, map, preview))
    if (target == null) {
        if (field == null && facility.loading) return AirportProgress()
        val message = if (field == null) "Airport details unavailable."
            else "Can’t check nearby TFRs without coordinates for ${field.code}."
        val retry = if (field == null) ::resolve else null
        if (id == null) {
            AirportPageLayout("Nearby TFRs", back, { switch(initialMap, model.browse.preview.value) }) {
                AirportStatus(false, message, retry)
            }
        } else {
            Column {
                DetailsBar(id, back)
                AirportStatus(false, message, retry)
            }
        }
        return
    }
    TfrDestination(
        model, localTime, back, id, target, initialMap,
        fetch = { force -> airport.loadTfrs(target, force) },
        switchAirport = ::switch,
        open = { open(AirportRoute.TfrDetails(it)) },
    )
}
