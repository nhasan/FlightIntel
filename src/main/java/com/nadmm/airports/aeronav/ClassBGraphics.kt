/*
 * FlightIntel for Pilots
 *
 * Copyright 2016-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.aeronav

/** Keep the FAA's exact filenames, including punctuation and shortened area names. */
private val classBAreas = buildMap {
    fun area(name: String, file: String, vararg airports: String) {
        val graphic = Publication(file, "$name Class B")
        for (faa in airports) put(faa, graphic)
    }

    area("Atlanta", "Atlanta_Class_B.pdf", "ATL")
    area("Boston", "Boston_Class_B.pdf", "BOS")
    area("Charlotte", "Charlotte_Class_B.pdf", "CLT")
    area("Chicago", "Chicago_Class_B.pdf", "ORD", "MDW")
    area("Cincinnati", "Cincinnati_Class_B.pdf", "CVG")
    area("Cleveland", "Cleveland_Class_B.pdf", "CLE")
    area("Dallas-Ft. Worth", "Dallas-Ft_Worth_Class_B.pdf", "DFW")
    area("Denver", "Denver_Class_B.pdf", "DEN")
    area("Detroit", "Detroit_Class_B.pdf", "DTW")
    area("Honolulu", "Honolulu_Class_B.pdf", "HNL")
    area("Houston", "Houston_Class_B.pdf", "IAH")
    area("Kansas City", "Kansas_City_Class_B.pdf", "MCI")
    area("Las Vegas", "Las_Vegas_Class_B.pdf", "LAS")
    area("Los Angeles", "Los_Angeles_Class_B.pdf", "LAX")
    area("Memphis", "Memphis_Class_B.pdf", "MEM")
    area("Miami", "Miami_Class_B.pdf", "MIA")
    area("Minneapolis", "Minneapolis_Class_B.pdf", "MSP")
    area("New Orleans", "New_Orleans_Class_B.pdf", "MSY")
    area("New York", "New_York_Class_B.pdf", "EWR", "JFK", "LGA")
    area("Orlando", "Orlando_Class_B.pdf", "MCO")
    area("Philadelphia", "Philadelphia_Class_B.pdf", "PHL")
    area("Phoenix", "Phoenix_Class_B.pdf", "PHX")
    area("Pittsburgh", "Pittsburgh_Class_B.pdf", "PIT")
    area("St. Louis", "St._Louis_Class_B.pdf", "STL")
    area("Salt Lake City", "Salt_Lake_Class_B.pdf", "SLC")
    area("San Diego", "San_Diego_Class_B.pdf", "SAN", "NKX")
    area("San Francisco", "San_Francisco_Class_B.pdf", "SFO")
    area("Seattle", "Seattle_Class_B.pdf", "SEA")
    area("Tampa", "Tampa_Class_B.pdf", "TPA")
    area("Washington Tri-Area", "Washington_Tri-Area_Class_B.pdf", "ADW", "BWI", "DCA", "IAD")
}

internal val classBFacilityList = classBAreas.keys.joinToString { "'$it'" }

/** The nearest airport in each area determines its order, even if several share a graphic. */
internal fun classBGraphics(airports: List<String>): List<Publication> =
    airports.mapNotNull(classBAreas::get).distinctBy { it.name }
