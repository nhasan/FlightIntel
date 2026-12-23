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

import com.nadmm.airports.utils.CoroutineIntentService

abstract class NoaaService(name: String) : CoroutineIntentService(name) {
    data class Result(
        val action: String,
        val type: String,
        val result: Any? = null,
    )

    companion object {
        internal const val AWC_HOST: String = "aviationweather.gov"

        const val STATION_ID: String = "STATION_ID"
        const val STATION_IDS: String = "STATION_IDS"
        const val CACHE_ONLY: String = "CACHE_ONLY"
        const val FORCE_REFRESH: String = "FORCE_REFRESH"

        const val TYPE: String = "TYPE"
        const val TYPE_TEXT: String = "TYPE_TEXT"
        const val ACTION: String = "ACTION"
        const val ACTION_GET_METAR: String = "flightintel.intent.wx.action.GET_METAR"
        const val ACTION_CACHE_METAR: String = "flightintel.intent.wx.action.CACHE_METAR"
    }
}
