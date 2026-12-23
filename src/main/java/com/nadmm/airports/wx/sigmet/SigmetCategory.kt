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

package com.nadmm.airports.wx.sigmet

import com.nadmm.airports.wx.chart.ChartProduct
import com.nadmm.airports.wx.chart.WeatherChart

internal enum class SigmetCategory(val label: String, code: String, override val description: String) : WeatherChart {
    ALL("All", "all", "All active SIGMETs"),
    CONVECTIVE("Convective", "cb", "Convective SIGMETs and Outlooks"),
    ICING("Icing", "ic", "Icing SIGMETs"),
    IFR("IFR", "if", "IFR SIGMETs"),
    TURBULENCE("Turbulence", "tb", "Turbulence SIGMETs");

    override val product get() = ChartProduct.SIGMET
    override val fileName = "sigmet_$code.gif"
}
