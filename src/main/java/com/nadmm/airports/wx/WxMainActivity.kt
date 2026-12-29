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

package com.nadmm.airports.wx

import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.ui.FlightIntelTheme

class WxMainActivity : ActivityBase() {
    private val session: WeatherSession by viewModels()
    private var localTime by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val start = initialRoute()
        setContent { FlightIntelTheme { WeatherHost(start, session, localTime) } }
    }

    override fun onResume() {
        super.onResume()
        localTime = prefShowLocalTime
    }

    private fun initialRoute(): WeatherRoute {
        if (intent.hasExtra(STATION)) return WeatherRoute.Station(intent.getStringExtra(STATION).orEmpty().trim())
        if (!intent.hasExtra(AIRPORT) && !intent.hasExtra(LOCATION) && !intent.hasExtra(RADIUS)) return WeatherRoute.Home
        val origin = IntentCompat.getParcelableExtra(intent, LOCATION, Location::class.java)
        return WeatherRoute.Nearby(
            fixedWeatherOrigin(
                origin?.latitude, origin?.longitude, origin?.altitude ?: 0.0, intent.getIntExtra(RADIUS, 0),
                stationId = null, icao = intent.getStringExtra(AIRPORT), faa = null,
            ),
        )
    }

    companion object {
        private const val STATION = "station"
        private const val AIRPORT = "airport"
        private const val LOCATION = "location"
        private const val RADIUS = "radius"

        fun station(context: Context, id: String) =
            Intent(context, WxMainActivity::class.java).putExtra(STATION, id)

        fun nearAirport(context: Context, code: String, location: Location, radius: Int) =
            Intent(context, WxMainActivity::class.java)
                .putExtra(AIRPORT, code)
                .putExtra(LOCATION, location)
                .putExtra(RADIUS, radius)
    }
}
