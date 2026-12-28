/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.wx

import android.location.Location
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.core.content.IntentCompat
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.LocationColumns
import com.nadmm.airports.ui.FlightIntelTheme

class NearbyWxActivity : ActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val location = IntentCompat.getParcelableExtra(intent, LocationColumns.LOCATION, Location::class.java)
        val origin = fixedWeatherOrigin(
            location?.latitude, location?.longitude, location?.altitude ?: 0.0,
            radius = intent.getIntExtra(LocationColumns.RADIUS, prefNearbyRadius),
            stationId = intent.getStringExtra(NoaaService.STATION_ID),
            icao = intent.getStringExtra(Airports.ICAO_CODE),
            faa = intent.getStringExtra(Airports.FAA_CODE),
        )
        setContent {
            FlightIntelTheme {
                if (origin == null) MissingWeatherOrigin(::finish)
                else WeatherScreen(origin, ::finish)
            }
        }
    }
}
