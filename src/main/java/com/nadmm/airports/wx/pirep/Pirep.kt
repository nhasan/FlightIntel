/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2025 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.wx.pirep

import com.nadmm.airports.wx.WxSymbol
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonIgnoreUnknownKeys

@Serializable
internal data class PirepSkyCondition(
    val skyCover: String = "",
    val baseFeetMSL: Int? = null,
    val topFeetMSL: Int? = null,
)

@Serializable
internal data class PirepTurbulenceCondition(
    val type: String = "",
    val intensity: String = "",
    val frequency: String = "",
    val baseFeetMSL: Int? = null,
    val topFeetMSL: Int? = null,
)

@Serializable
internal data class PirepIcingCondition(
    val type: String = "",
    val intensity: String = "",
    val baseFeetMSL: Int? = null,
    val topFeetMSL: Int? = null,
)

internal enum class PirepFlags {
    NoTimeStamp, AglIndicated, BadLocation, NoFlightLevel, FlightLevelRange,
}

// Older files also stored a guessed facility, rounded distance, bearing and partially decoded remarks.
// Derive these from the original report and selected station every time the cache is read.
@JsonIgnoreUnknownKeys
@Serializable
internal class PirepEntry(
    var observationTime: Long? = null,
    var reportType: String = "",
    var rawText: String = "",
    var aircraftRef: String = "",
    var latitude: Double? = null,
    var longitude: Double? = null,
    var altitudeFeetMsl: Int? = null,
    var visibilitySM: Int? = null,
    var tempCelsius: Float? = null,
    var windDirDegrees: Int? = null,
    var windSpeedKnots: Int? = null,
    var vertGustKnots: Int? = null,
    val flags: MutableList<PirepFlags> = mutableListOf(),
    val skyConditions: MutableList<PirepSkyCondition> = mutableListOf(),
    val wxList: MutableList<WxSymbol> = mutableListOf(),
    val turbulenceConditions: MutableList<PirepTurbulenceCondition> = mutableListOf(),
    val icingConditions: MutableList<PirepIcingCondition> = mutableListOf(),
)

@Serializable
internal data class Pirep(
    val fetchTime: Long,
    val stationId: String,
    val entries: List<PirepEntry> = emptyList(),
)
