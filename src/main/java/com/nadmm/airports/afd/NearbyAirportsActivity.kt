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

import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.core.content.IntentCompat
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.LocationColumns
import com.nadmm.airports.ui.FlightIntelTheme

class NearbyAirportsActivity : ActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val location = IntentCompat.getParcelableExtra(intent, LocationColumns.LOCATION, Location::class.java)
        val origin = fixedAirportOrigin(
            siteNumber = intent.getStringExtra(Airports.SITE_NUMBER),
            icao = intent.getStringExtra(Airports.ICAO_CODE),
            faa = intent.getStringExtra(Airports.FAA_CODE),
            latitude = location?.latitude, longitude = location?.longitude, altitudeMeters = location?.altitude ?: 0.0,
        )
        setContent {
            FlightIntelTheme {
                if (origin == null) MissingAirportOrigin(::finish)
                else AirportsScreen(origin, ::finish)
            }
        }
    }

    companion object {
        internal fun nearAirport(context: Context, airport: AirportListDataModel) =
            Intent(context, NearbyAirportsActivity::class.java).apply {
                putExtra(Airports.SITE_NUMBER, airport.siteNumber)
                putExtra(Airports.ICAO_CODE, airport.icao)
                putExtra(Airports.FAA_CODE, airport.faa)
                // Use the published coordinates. Airport Details also has a fallback point for missing data.
                if (airport.latitude != null && airport.longitude != null) {
                    putExtra(LocationColumns.LOCATION, Location("").apply {
                        latitude = airport.latitude
                        longitude = airport.longitude
                        altitude = (airport.elevation ?: 0f) * 0.3048
                    })
                }
            }
    }
}
