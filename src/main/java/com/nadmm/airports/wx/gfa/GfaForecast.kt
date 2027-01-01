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

package com.nadmm.airports.wx.gfa

import android.os.Parcelable
import com.nadmm.airports.wx.chart.ChartProduct
import com.nadmm.airports.wx.chart.WeatherChart
import kotlinx.parcelize.Parcelize

// Keep the regional choices in map order, from the northwestern corner across each row.
internal enum class GfaRegion(val code: String, val label: String) {
    US("us", "Continental US"),
    NORTHWEST("nw", "Northwest"), NORTH_CENTRAL("nc", "North Central"), NORTHEAST("ne", "Northeast"),
    WEST("w", "West"), CENTRAL("c", "Central"), EAST("e", "East"),
    SOUTHWEST("sw", "Southwest"), SOUTH_CENTRAL("sc", "South Central"), SOUTHEAST("se", "Southeast"),
}

internal enum class GfaLayer(val code: String, val label: String) {
    CLOUDS("clouds", "Clouds"), SURFACE("sfc", "Surface"),
}

@Parcelize
internal data class GfaForecast(
    val region: GfaRegion = GfaRegion.US,
    val layer: GfaLayer = GfaLayer.CLOUDS,
    val hour: Int = 3,
) : Parcelable, WeatherChart {
    init {
        require(hour in hours)
    }

    // The AWC product name is also the key used by the existing station-independent cache.
    override val product get() = ChartProduct.GFA
    override val zoomKey get() = region.code
    override val fileName get() = "F${hour.toString().padStart(2, '0')}_gfa_${layer.code}_${region.code}.png"
    override val description get() = "${region.label}, ${layer.label}, $hour hour forecast"

    companion object {
        val hours = listOf(3, 6, 9, 12, 15, 18)
    }
}
