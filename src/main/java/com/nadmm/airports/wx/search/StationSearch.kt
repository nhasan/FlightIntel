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

package com.nadmm.airports.wx.search

import com.nadmm.airports.data.MIN_SEARCH_LENGTH
import java.text.Normalizer

internal class SearchStation(
    val id: String,
    val name: String,
    val location: String,
    val sensor: String,
    val latitude: Double?,
    val longitude: Double?,
    val faa: String,
    val airportName: String,
) {
    val subtitle = listOf(location, sensor).filter(String::isNotBlank).joinToString(" · ")
}

/** Index the installed catalog once per search screen, without looking up observations. */
internal class StationSearch(stations: List<SearchStation>) {
    private class Entry(val station: SearchStation) {
        val names = listOf(station.name, station.airportName, station.location)
            .filter(String::isNotBlank).map { it.searchKey() }.distinct()
    }

    private val entries = stations.distinctBy { it.id }.sortedBy { it.id }.map(::Entry)

    fun find(query: String): List<SearchStation> {
        val key = query.searchKey()
        if (key.length < MIN_SEARCH_LENGTH) return emptyList()
        val words = key.split(' ')
        val matches = Array(4) { mutableListOf<SearchStation>() }
        for (entry in entries) {
            val station = entry.station
            val rank = when {
                key == station.id || key == station.faa -> 0
                station.id.startsWith(key) || station.faa.startsWith(key) -> 1
                entry.names.any { it.startsWith(key) } -> 2
                words.all { word -> entry.names.any { word in it } } -> 3
                else -> continue
            }
            matches[rank].add(station)
        }
        return matches.flatMap { it }
    }
}

private val accentsAndApostrophes = Regex("[\\p{M}'’]+")
private val separators = Regex("[^\\p{L}\\p{N}]+")

private fun String.searchKey() = Normalizer.normalize(this, Normalizer.Form.NFD)
    .uppercase().replace(accentsAndApostrophes, "").replace(separators, " ").trim()
