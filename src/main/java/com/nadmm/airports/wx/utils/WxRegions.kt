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
package com.nadmm.airports.wx.utils


object WxRegions {
    val RegionCodes: Map<String, String> = mapOf(
        "US" to "Continental USA",
        "ALB" to "Albany, NY",
        "ABQ" to "Albuquerque, NM",
        "AUS" to "Austin, TX",
        "BWI" to "Baltimore, MD",
        "CLT" to "Charlotte, NC",
        "COD" to "Cody, WY",
        "DEN" to "Denver, CO",
        "DTW" to "Detroit, MI",
        "EVV" to "Evansville, IN",
        "LAS" to "Las Vegas, NV",
        "LWS" to "Lewiston, ID",
        "LIT" to "Little Rock, AR",
        "MSP" to "Minneapolis, MN",
        "MGM" to "Montgomery, AL",
        "PIR" to "Pierre, SD",
        "TPA" to "Tampa, FL",
        "ICT" to "Wichita, KS",
        "WMC" to "Winnemucca, NV"
    )
}