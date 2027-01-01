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

package com.nadmm.airports.wx.icing

import android.os.Parcelable
import com.nadmm.airports.wx.chart.ChartProduct
import com.nadmm.airports.wx.chart.WeatherChart
import kotlinx.parcelize.Parcelize

// Picker order is also the order used by the previous and next altitude buttons.
internal enum class IcingAltitude(val code: String, val label: String) {
    MAX("max", "Max in Column"),
    MSL_1000("010", "1,000 ft MSL"),
    MSL_3000("030", "3,000 ft MSL"),
    MSL_6000("060", "6,000 ft MSL"),
    MSL_9000("090", "9,000 ft MSL"),
    MSL_12000("120", "12,000 ft MSL"),
    MSL_15000("150", "15,000 ft MSL"),
    FL180("180", "FL180"),
    FL210("210", "FL210"),
    FL240("240", "FL240"),
    FL270("270", "FL270"),
}

@Parcelize
internal data class IcingForecast(
    val hour: Int = 0,
    val altitude: IcingAltitude = IcingAltitude.MAX,
) : Parcelable, WeatherChart {
    init {
        require(hour in hours)
    }

    override val product get() = ChartProduct.ICING
    override val fileName: String
        get() {
            val period = if (hour == 0) "F00_cip" else "F${hour.toString().padStart(2, '0')}_fip"
            return "${period}_${altitude.code}_sev.gif"
        }
    override val description get() = "Icing severity, ${altitude.label}, ${periodLabel(hour)}"

    fun step(delta: Int) = IcingAltitude.entries.getOrNull(altitude.ordinal + delta)?.let { copy(altitude = it) }

    companion object {
        val hours = listOf(0, 1, 2, 3, 6, 9, 12, 15, 18)

        fun periodLabel(hour: Int) = if (hour == 0) "Analysis" else "$hour hour forecast"
    }
}
