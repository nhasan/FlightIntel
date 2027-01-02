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

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.afd.AirportDetailsViewModel
import com.nadmm.airports.afd.AirportListOrigin
import com.nadmm.airports.afd.AirportProgress
import com.nadmm.airports.afd.AirportRecordPage
import com.nadmm.airports.afd.AirportRoute
import com.nadmm.airports.afd.AirportStatus
import com.nadmm.airports.ui.NoticeToolbar
import com.nadmm.airports.wx.chart.WeatherCharts

/** The overview has already queried these stations. Only reuse them for the same search radius. */
internal class AirportWeatherList(
    val initial: AirportRoute.NearbyWeather,
    val reference: WeatherAirport,
    val stations: List<WeatherStation>?,
    private val switch: (AirportRoute.NearbyWeather) -> Unit,
) {
    fun switchAirport(map: Boolean, order: WeatherOrder) = switch(AirportRoute.NearbyWeather(map, order))
}

internal fun AirportListOrigin.Fixed.weatherOrigin(radius: Int) = fixedWeatherOrigin(
    code, latitude, longitude, radius, isStation = false, altitudeMeters = altitudeMeters,
)

/** Recreate a child directly from its airport and station IDs, without loading all the parent feeds. */
@Composable
internal fun ActivityBase.AirportWeatherPage(
    airport: AirportDetailsViewModel, page: AirportRoute.Page, charts: WeatherCharts?, localTime: Boolean,
    back: () -> Unit, open: (AirportRoute) -> Unit,
) {
    val data = airport.current
    val current = data?.overview?.airport
    AirportRecordPage(Unit, { current ?: airport.catalog.identity() }) { result, retry ->
        val field = current ?: result.data
        val reference = remember(field) { field?.weatherAirport() }
        if (page is AirportRoute.WeatherStation) {
            // A missing airport position need not make a station's own reports unavailable.
            val station = page.station
            if (station.id.isBlank()) MissingWeatherOrigin(back, missingStation = true)
            else WeatherDetailsScreen(
                station, airport.weatherSession, checkNotNull(charts), localTime, back, airport = reference,
                switch = { tab -> open(AirportRoute.SwitchStation(WeatherRoute.SwitchStation(station.id, tab))) },
            )
            return@AirportRecordPage
        }
        check(page is AirportRoute.NearbyWeather)
        fun switch(target: AirportRoute.NearbyWeather) = open(AirportRoute.SwitchAirport(airport.catalog.site, target))
        var radius by remember { mutableIntStateOf(prefNearbyRadius) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { radius = prefNearbyRadius }
        val nearby = reference?.origin?.weatherOrigin(radius)
        if (reference == null || nearby == null) {
            if (field == null && result.loading) return@AirportRecordPage AirportProgress()
            Column {
                NoticeToolbar("Nearby Weather", null, back, switchAirport = { switch(page) }) {}
                val message = when {
                    field == null -> "Airport details unavailable."
                    reference == null -> "Can’t check nearby weather without coordinates for ${field.code}."
                    else -> "The nearby search radius is unavailable."
                }
                AirportStatus(false, message, retry.takeIf { field == null })
            }
            return@AirportRecordPage
        }
        WeatherScreen(
            nearby, airport.weatherSession, back,
            open = { id -> open(AirportRoute.WeatherStation(WeatherRoute.Station(id))) },
            airport = AirportWeatherList(page, reference, data?.takeIf { it.radius == radius }?.weather?.stations, ::switch),
        )
    }
}
