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

package com.nadmm.airports.wx.utils

import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.wx.metar.Metar
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

internal fun observationAge(observedAt: Long, now: Long): String {
    val minutes = (now - observedAt).coerceAtLeast(0L) / 1.minutes.inWholeMilliseconds
    return when {
        minutes == 0L -> "Just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 1440 -> "${minutes / 60}h ${minutes % 60}m ago"
        else -> "${minutes / 1440}d ${minutes / 60 % 24}h ago"
    }
}

internal fun isStaleObservation(observedAt: Long, now: Long) = now - observedAt > 3.hours.inWholeMilliseconds

/** Use the METAR's reported wind direction here. The station symbol is rotated separately. */
internal fun Metar.windSummary(): String? {
    if (windSpeedKnots !in 0 until Int.MAX_VALUE) return null
    if (windSpeedKnots == 0) return "Calm"
    return buildString {
        when (windDirDegrees) {
            0 -> append("VRB ")
            in 1..360 -> append(FormatUtils.formatDegrees(windDirDegrees)).append(' ')
            else -> if (rawText?.contains(" VRB") == true) append("VRB ")
        }
        append(windSpeedKnots)
        if (windGustKnots in 1 until Int.MAX_VALUE) append('G').append(windGustKnots)
        append("\u00a0kt")
    }
}

internal fun Metar.conditionSummary(includeWind: Boolean = false) = buildList {
    if (visibilitySM >= 0 && visibilitySM < Float.MAX_VALUE) {
        val visibility = if (visibilitySM == 10.1f) "10+ SM" else FormatUtils.formatStatuteMiles(visibilitySM)
        add(visibility.replace(' ', '\u00a0'))
    }
    if (includeWind) windSummary()?.let(::add)
    val ceiling = WxUtils.getCeiling(skyConditions)
    val sky = if (ceiling.skyCover == "NSC") skyConditions.firstOrNull() else ceiling
    val height = sky?.cloudBaseAGL?.takeIf { it in 1 until Int.MAX_VALUE }
        ?.let { FormatUtils.formatFeet(it.toFloat()).replace(' ', '\u00a0') }
    when (sky?.skyCover) {
        "CLR", "SKC" -> add("Sky clear")
        "OVX" -> add("Ceiling indefinite")
        "BKN", "OVC" -> add(if (height != null) "Ceiling $height" else sky.description)
        "SCT", "FEW" -> add(listOfNotNull(sky.skyCover, height).joinToString(" "))
        "NSC" -> add("No significant clouds")
    }
    for (weather in wxList) {
        if (weather.symbol != "NSW" && weather.description.isNotBlank()) add(weather.description)
    }
}.joinToString("\u00a0· ")

internal fun Metar.measurementsSummary() = buildList {
    windSummary()?.let(::add)
    val temperature = tempCelsius.takeIf { it.isFinite() && it != Float.MAX_VALUE }
        ?.let(FormatUtils::formatTemperatureF)
    val dewPoint = dewpointCelsius.takeIf { it.isFinite() && it != Float.MAX_VALUE }
        ?.let(FormatUtils::formatTemperatureF)
    when {
        temperature != null && dewPoint != null -> add("$temperature/\u2060$dewPoint")
        temperature != null -> add(temperature)
        dewPoint != null -> add("Dew $dewPoint")
    }
    if (altimeterHg > 0 && altimeterHg < Float.MAX_VALUE) {
        add(FormatUtils.formatAltimeterHg(altimeterHg).replace(' ', '\u00a0'))
    }
}.joinToString("\u00a0· ")
