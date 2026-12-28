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

import android.content.Intent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.permissions.rememberLocationHost
import com.nadmm.airports.ui.InlineFeedback

internal sealed interface AirportListOrigin {
    data object Device : AirportListOrigin

    data class Fixed(
        val siteNumber: String, val code: String,
        val latitude: Double, val longitude: Double, val altitudeMeters: Double,
    ) : AirportListOrigin
}

/** A child launch always needs a real reference site, even when its FAA code is shared. */
internal fun fixedAirportOrigin(
    siteNumber: String?, icao: String?, faa: String?, latitude: Double?, longitude: Double?, altitudeMeters: Double,
): AirportListOrigin.Fixed? {
    if (siteNumber.isNullOrBlank() || latitude == null || latitude !in -90.0..90.0 ||
        longitude == null || longitude !in -180.0..180.0
    ) return null
    val code = icao?.trim()?.takeIf { it.isNotEmpty() } ?: faa?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return AirportListOrigin.Fixed(
        siteNumber.trim(), code, latitude, longitude, altitudeMeters.takeIf(Double::isFinite) ?: 0.0,
    )
}

@Composable
internal fun ActivityBase.AirportsScreen(origin: AirportListOrigin, navigate: () -> Unit) {
    val model: AirportsViewModel = viewModel()
    val host = when (origin) {
        AirportListOrigin.Device -> rememberLocationHost(
            onPosition = { model.locate(it, prefNearbyRadius) },
            onUnavailable = model::locationUnavailable,
        )
        is AirportListOrigin.Fixed -> {
            // Settings can be reached through another airport's details.
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.loadFixed(origin, prefNearbyRadius) }
            null
        }
    }
    AirportLists(
        model, originId = (origin as? AirportListOrigin.Fixed)?.code, locationHost = host,
        alwaysNearby = prefAlwaysShowNearby, navigate = navigate, search = ::searchAirports,
        open = { airport ->
            startActivity(Intent(this, AirportActivity::class.java).apply {
                putExtra(Airports.SITE_NUMBER, airport.siteNumber)
                putExtra(Airports.FAA_CODE, airport.faa)
                putExtra(Airports.ICAO_CODE, airport.icao)
            })
        },
    )
}

private fun ActivityBase.searchAirports() = startActivity(Intent(this, SearchActivity::class.java))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActivityBase.MissingAirportOrigin(back: () -> Unit) {
    Scaffold(
        topBar = {
            AirportToolbar(stringResource(R.string.nearby_airports), null, back, ::searchAirports)
        },
    ) { padding ->
        InlineFeedback(
            "The selected airport’s location is unavailable.",
            Modifier.padding(padding).padding(horizontal = 16.dp), actionLabel = "Go back", onAction = back,
        )
    }
}
