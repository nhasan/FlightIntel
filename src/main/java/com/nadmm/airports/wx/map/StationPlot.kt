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

package com.nadmm.airports.wx.map

import com.nadmm.airports.wx.SkyCondition
import com.nadmm.airports.wx.WeatherRow
import com.nadmm.airports.wx.WxSymbol
import com.nadmm.airports.wx.baseColor
import com.nadmm.airports.wx.metar.Metar
import com.nadmm.airports.wx.utils.WindBarb
import com.nadmm.airports.wx.utils.WxUtils
import com.nadmm.airports.wx.utils.isStaleObservation
import com.nadmm.airports.wx.utils.reported
import java.util.Locale
import kotlin.math.roundToInt

/** A north-up aviation station model. Direction is true, even when the list shows a magnetic course. */
internal class StationPlot(val row: WeatherRow, now: Long) {
    private val metar = row.report?.metar
    val id = row.station.id
    val color = row.category.baseColor
    val saved = row.report?.saved == true
    val stale = row.observedAt?.let { isStaleObservation(it, now) } == true
    val sky = metar?.let {
        // Resolve codes again because a saved resource ID can belong to an earlier build.
        SkyCondition.of(it.skyConditions.lastOrNull()?.skyCover ?: "SKM").drawable
    }
    val weather = metar?.wxList?.firstNotNullOfOrNull {
        WxSymbol.iconFor(it.symbol).takeIf { icon -> icon != 0 && it.symbol != "NSW" }
    }
    val temperature = metar?.tempCelsius?.fahrenheit()
    val dewPoint = metar?.dewpointCelsius?.fahrenheit()
    val visibility = metar?.visibilitySM?.takeIf { it.reported && it >= 0f }?.let {
        if (it == 10.1f) "10+" else "%.2f".format(Locale.US, it).trimEnd('0').trimEnd('.')
    }
    val altimeter = metar?.altimeterHg?.takeIf { it.reported && it > 0f }?.let {
        threeDigits((it * 100).roundToInt() % 1000)
    }
    val ceiling = metar?.ceilingHundreds()
    val calm = metar?.windSpeedKnots == 0
    val variable = metar != null && metar.windSpeedKnots in 1 until Int.MAX_VALUE &&
        (metar.windDirDegrees == 0 || metar.rawText?.contains(" VRB") == true)
    val barb = metar?.takeIf { !variable && WxUtils.isWindAvailable(it) }?.let {
        WindBarb(it.windDirDegrees, it.windSpeedKnots)
    }
    val gust = metar?.windGustKnots?.takeIf { it in 1 until Int.MAX_VALUE }?.let { "G$it" }

    private fun Float.fahrenheit() = if (reported) "%.0f".format(Locale.US, WxUtils.celsiusToFahrenheit(this)) else null

    private fun Metar.ceilingHundreds(): String? {
        val layer = WxUtils.getCeiling(skyConditions)
        val feet = when (layer.skyCover) {
            "BKN", "OVC" -> layer.cloudBaseAGL.takeIf { it in 1 until Int.MAX_VALUE }
            "OVX" -> vertVisibilityFeet.takeIf { it in 0 until Int.MAX_VALUE }
            else -> null
        }
        return feet?.let { threeDigits(it / 100) }
    }

    private fun threeDigits(value: Int) = value.toString().padStart(3, '0')
}
