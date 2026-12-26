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

package com.nadmm.airports.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** Keep the same file as AndroidX Preference, including data saved outside Settings. */
internal val Context.flightPreferences: SharedPreferences
    get() = getSharedPreferences("${packageName}_preferences", Context.MODE_PRIVATE)

internal enum class HomeScreen(val stored: String, val label: String) {
    AIRPORTS("A/FD", "Airports"),
    WEATHER("Weather", "Weather"),
}

internal val nearbyRadii = listOf(10, 30, 50)

internal data class SettingsValues(
    val homeAirport: String,
    val homeScreen: HomeScreen,
    val alwaysNearby: Boolean,
    val localTime: Boolean,
    val useGps: Boolean,
    val radiusNm: Int,
    val mobileData: Boolean,
)

/** Read each setting on demand so a returning screen sees the latest choice. */
internal class FlightSettings(private val prefs: SharedPreferences) {
    var homeAirport: String
        get() = prefs.getString(HOME_AIRPORT, null).orEmpty().trim().uppercase()
        set(value) {
            val code = value.trim().uppercase()
            prefs.edit { if (code.isEmpty()) remove(HOME_AIRPORT) else putString(HOME_AIRPORT, code) }
        }

    var homeScreen: HomeScreen
        get() = if (prefs.getString(HOME_SCREEN, null) == HomeScreen.WEATHER.stored) HomeScreen.WEATHER
            else HomeScreen.AIRPORTS
        set(value) = prefs.edit { putString(HOME_SCREEN, value.stored) }

    var alwaysNearby: Boolean
        get() = prefs.getBoolean(ALWAYS_NEARBY, false)
        set(value) = prefs.edit { putBoolean(ALWAYS_NEARBY, value) }

    // Previously an XML default could write false on launch. Honor any saved UTC choice.
    var localTime: Boolean
        get() = prefs.getBoolean(LOCAL_TIME, true)
        set(value) = prefs.edit { putBoolean(LOCAL_TIME, value) }

    var useGps: Boolean
        get() = prefs.getBoolean(USE_GPS, true)
        set(value) = prefs.edit { putBoolean(USE_GPS, value) }

    var radiusNm: Int
        get() = prefs.getString(NEARBY_RADIUS, null)?.toIntOrNull()?.takeIf { it in nearbyRadii } ?: 30
        set(value) {
            require(value in nearbyRadii)
            prefs.edit { putString(NEARBY_RADIUS, value.toString()) }
        }

    var mobileData: Boolean
        get() = prefs.getBoolean(MOBILE_DATA, false)
        set(value) = prefs.edit { putBoolean(MOBILE_DATA, value) }

    var disclaimerAgreed: Boolean
        get() = prefs.getBoolean(DISCLAIMER_AGREED, false)
        set(value) = prefs.edit { putBoolean(DISCLAIMER_AGREED, value) }

    fun read() = SettingsValues(homeAirport, homeScreen, alwaysNearby, localTime, useGps, radiusNm, mobileData)

    private companion object {
        const val HOME_AIRPORT = "home_airport"
        const val HOME_SCREEN = "home_screen"
        const val ALWAYS_NEARBY = "always_show_nearby"
        const val LOCAL_TIME = "show_local_time"
        const val USE_GPS = "location_use_gps"
        const val NEARBY_RADIUS = "location_nearby_radius"
        const val MOBILE_DATA = "auto_download_on_3G"
        const val DISCLAIMER_AGREED = "disclaimer_agreed"
    }
}
