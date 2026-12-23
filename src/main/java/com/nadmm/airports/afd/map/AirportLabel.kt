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

package com.nadmm.airports.afd.map

import com.nadmm.airports.afd.AirportListDataModel
import kotlin.math.roundToInt

/** A sectional-style field data block, prepared once per airport, outside the map's draw loop. */
internal class AirportLabel(airport: AirportListDataModel) {
    val identifier = listOf(airport.code)
    val compact: List<String>
    val radio: List<String>
    val full: List<String>

    init {
        val privateUse = if (airport.use == "PR") " Pvt" else ""
        val code = airport.code + privateUse
        val name = airport.name.trim().uppercase()
        val heading = if (name.isEmpty()) code else "$name (${airport.code})$privateUse"
        val facts = airport.fieldData()
        compact = listOfNotNull(code, facts)
        if (airport.operational) {
            val towered = airport.tower == "Y"
            val tower = airport.channels?.tower?.takeIf { towered }?.chartFrequency()
            val ctaf = airport.ctaf.chartFrequency()
            val unicom = airport.unicom.chartFrequency()
            val hours = airport.towerHours
            val partTime = towered && hours.isNotBlank() && hours != "24" && !hours.startsWith("SEE ")
            val primary = when {
                tower != null -> {
                    val star = if (partTime) "★" else ""
                    val common = if (ctaf != null && ctaf == tower) " Ⓒ" else ""
                    "CT $tower$star$common"
                }
                ctaf != null -> "$ctaf Ⓒ"
                unicom != null -> "UNICOM $unicom"
                else -> null
            }
            radio = listOfNotNull(code, primary, facts)
            full = buildList {
                add(heading)
                if (tower != null && primary != null) add(primary)
                val atis = airport.channels?.atis?.chartFrequency()
                if (atis != null) add("ATIS $atis")
                else airport.weatherChannel?.let { channel ->
                    channel.frequency.chartFrequency()?.let { add("${channel.sensor} $it") }
                }
                val advisory = when {
                    unicom == null || unicom == tower -> null
                    unicom == ctaf -> "$unicom Ⓒ"
                    facts == null -> "UNICOM $unicom"
                    else -> unicom
                }
                val data = listOfNotNull(facts, advisory).joinToString("  ")
                if (data.isNotBlank()) add(data)
                if (ctaf != null && ctaf != tower && ctaf != unicom) add("$ctaf Ⓒ")
                if (airport.use == "PU" && (airport.tower == "N" || partTime) && airport.rightTraffic.isNotEmpty()) {
                    add("RP " + airport.rightTraffic.joinToString(","))
                }
            }
        } else {
            radio = compact
            full = listOfNotNull(heading, facts)
        }
    }
}

/** FAA IAC 2 §3.9.2.5.9 uses 70 feet as the dividing point for the next hundred. */
internal fun runwayHundreds(feet: Int): Int = feet / 100 + if (feet % 100 >= 70) 1 else 0

private fun AirportListDataModel.fieldData(): String? {
    if (!operational) return if (status == "CI" || status == "CP") "CLOSED" else null
    val msl = elevation?.takeIf(Float::isFinite)?.roundToInt()?.let {
        when {
            it == 0 -> "00"
            it < 0 -> "MINUS ${-it}"
            else -> it.toString()
        }
    }
    if (siteNumber.endsWith('H')) return msl
    val length = longestRunway?.lengthFeet?.let(::runwayHundreds)?.takeIf { it > 0 }
    val lights = when {
        !hasRunwayLights || use != "PU" -> "–"
        lightingSchedule == "SS-SR" -> "L"
        else -> "*L"
    }
    if (msl == null && length == null && lights == "–") return null
    return "${msl ?: "–"} $lights ${length ?: "–"}"
}

/** Drop only insignificant trailing zeros. Keep one decimal for a whole MHz channel. */
private fun String.chartFrequency(): String? {
    if (this == "Multiple") return this
    val text = trim()
    val mhz = text.toDoubleOrNull() ?: return null
    if (mhz !in 108.0..<137.0) return null
    val fraction = text.substringAfter('.', "").trimEnd('0').ifEmpty { "0" }
    return text.substringBefore('.') + "." + fraction
}
