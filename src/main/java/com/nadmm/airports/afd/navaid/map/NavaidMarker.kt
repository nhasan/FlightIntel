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

package com.nadmm.airports.afd.navaid.map

import com.nadmm.airports.afd.navaid.Navaid
import com.nadmm.airports.ui.map.MappedFacility
import com.nadmm.airports.ui.map.SectionalBlock
import com.nadmm.airports.ui.map.SectionalMarker
import com.nadmm.airports.ui.map.mapPoint

internal enum class NavaidSymbol(val label: String) {
    VOR("VOR"), VOR_DME("VOR/DME"), VORTAC("VORTAC"), TACAN("TACAN"), DME("DME"),
    NDB("NDB and marine NDB"), NDB_DME("NDB/DME"), VOT("VOR test facility"), MARKER("Fan marker"),
    OTHER("Other facility");

    companion object {
        fun forType(type: String) = when (type) {
            "VOR" -> VOR
            "VOR/DME" -> VOR_DME
            "VORTAC" -> VORTAC
            "TACAN" -> TACAN
            "DME" -> DME
            "NDB", "MARINE NDB" -> NDB
            "NDB/DME" -> NDB_DME
            "VOT" -> VOT
            "FAN MARKER" -> MARKER
            else -> OTHER
        }
    }
}

internal class NavaidMarker(val navaid: Navaid) : SectionalMarker(navaid.rowId.toString(), navaid.ident) {
    val kind = NavaidSymbol.forType(navaid.type)
    override val details = buildList {
        val heading = if (kind == NavaidSymbol.VOT) "${navaid.ident} VOT" else navaid.ident
        val radio = navaid.frequency?.substringBefore(' ') ?: navaid.channelLabel
        val compact = listOfNotNull(heading, radio)
        val named = compact + listOfNotNull(navaid.name.uppercase().takeIf(String::isNotEmpty))
        navaid.morse?.let { add(SectionalBlock(named + it, 10.0)) }
        if (named != compact) add(SectionalBlock(named, 8.0))
        if (compact != identifier.lines) add(SectionalBlock(compact, 7.0))
    }
}

internal fun navaidMarkers(rows: List<Navaid>) = rows.mapNotNull { station ->
    val point = mapPoint(station.latitude, station.longitude) ?: return@mapNotNull null
    MappedFacility(point, NavaidMarker(station))
}.sortedBy { it.marker.id }
