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

import androidx.annotation.DrawableRes
import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.wx.SkyCondition
import com.nadmm.airports.wx.WxSymbol
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class ReportField(
    val label: String?, val value: String, @param:DrawableRes val icon: Int = 0, val barb: WindBarb? = null,
    val continuation: Boolean = false,
)

internal val reportTime: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, HH:mm z", Locale.US)
internal val Float.reported get() = isFinite() && this != Float.MAX_VALUE

// XML can contain NaN or overflow to infinity. Treat either as missing before caching the report as JSON.
internal fun String.floatMeasurement(): Float = toFloatOrNull()?.takeIf(Float::isFinite) ?: Float.MAX_VALUE

internal fun windDirection(degrees: Int) =
    "${GeoUtils.getCardinalDirection(degrees.toFloat())} ${FormatUtils.formatDegrees(degrees)} true"

internal fun windField(dir: Int, speed: Int, gust: Int, declination: Float, variable: Boolean = false): ReportField? {
    if (speed !in 0 until Int.MAX_VALUE) return null
    if (speed == 0) return ReportField("Wind", "Calm")
    val wind = buildString {
        when {
            dir in 1..360 -> append(windDirection(dir)).append(" at ")
            dir == 0 || variable -> append("Variable at ")
        }
        append("$speed kt")
        if (gust in 1 until Int.MAX_VALUE) append(" G$gust")
    }
    if (dir !in 1..360) return ReportField("Wind", wind)
    val rotation = GeoUtils.applyDeclination(dir, declination)
    return ReportField("Wind", wind, barb = WindBarb(rotation, speed))
}

// Cached drawable IDs can be from a previous version of the app.
internal fun List<SkyCondition>.displayLayers() = filter { it.skyCover != "SKM" }.map {
    SkyCondition.of(it.skyCover, it.cloudBaseAGL.takeIf { height -> height in 1 until Int.MAX_VALUE } ?: 0, it.cloudType)
}

internal fun List<SkyCondition>.ceilingField(): ReportField? {
    val ceiling = WxUtils.getCeiling(this)
    val value = when {
        ceiling.skyCover == "NSC" -> return null
        ceiling.skyCover == "OVX" -> "Indefinite"
        ceiling.cloudBaseAGL == 0 -> ceiling.description
        else -> FormatUtils.formatFeetAgl(ceiling.cloudBaseAGL.toFloat())
    }
    return ReportField("Ceiling", value, ceiling.drawable)
}

internal fun List<WxSymbol>.weatherFields() = filter { it.description.isNotBlank() }
    .mapIndexed { index, wx ->
        ReportField(
            if (index == 0) "Weather" else null, wx.description, WxSymbol.iconFor(wx.symbol),
            continuation = index > 0,
        )
    }
