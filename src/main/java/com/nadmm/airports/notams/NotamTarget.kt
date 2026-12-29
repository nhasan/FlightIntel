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

package com.nadmm.airports.notams

import java.time.ZoneId

/** The location feed is shared. Only an airport shows the entire response. */
internal class NotamTarget(
    val location: String,
    val name: String?,
    val navaidType: String? = null,
    val zone: ZoneId? = null,
    val airport: NotamPosition? = null,
    val displayCode: String = location,
) {
    fun displayZone(local: Boolean): ZoneId? = if (local) zone ?: ZoneId.systemDefault() else null

    fun emptyMessage(empty: Boolean, saved: Boolean, searching: Boolean, filtered: Boolean, preview: Boolean) = when {
        empty && saved -> "No matching NOTAMs in the saved data"
        empty && preview -> "No NOTAMs in this preview"
        empty && navaidType != null -> "No NOTAMs for this $navaidType"
        empty -> "No current NOTAMs for $displayCode"
        searching && filtered -> "No NOTAMs match your search and filters"
        searching -> "No NOTAMs match your search"
        else -> "No NOTAMs match the filters"
    }

    val mapLabel = listOfNotNull(displayCode, name).filter(String::isNotBlank).joinToString(NotamDisplay.SEPARATOR)
    // Earlier versions shared a visit between all the navaids at an identifier.
    val previousSeenKey = navaidType?.let { "$location/NAVAIDS" }
    val seenKey = if (navaidType == null) location else "$previousSeenKey/$navaidType"
    private val stationName = name.orEmpty().trim().uppercase()

    /** Keep all applicable text, even if two notices cannot be told apart by published ID. */
    fun items(notices: List<Notam>): List<NotamItem> {
        val scoped = notices.mapNotNull(::item)
        val counts = scoped.groupingBy { it.key }.eachCount()
        return scoped.mapIndexed { index, item ->
            if (item.identified && counts[item.key] == 1) item
            else item.copy(key = "unlinked/${item.version}/$index", identified = false)
        }
    }

    fun item(notice: Notam): NotamItem? {
        if (navaidType == null) return NotamItem.from(notice, location)
        val reported = notice.location?.trim().orEmpty()
        if (reported.isNotEmpty() && !reported.equals(location, ignoreCase = true)) return null
        val equipment = equipment(notice) ?: return null
        val component = when (navaidType) {
            "VOR/DME" -> equipment == "VOR" || equipment == "DME"
            "VORTAC" -> equipment == "VOR" || equipment == "TACAN" || equipment == "DME"
            "TACAN" -> equipment == "DME"
            "NDB/DME" -> equipment == "NDB" || equipment == "DME"
            "MARINE NDB" -> equipment == "NDB"
            else -> false
        }
        if (equipment != navaidType && !component) return null

        val item = NotamItem.from(notice, location)
        // Some ICAO copies prefix the location or omit NAV, which the general grouping cannot infer.
        return if (item.subject == NotamSubject.NAVAIDS) item else item.copy(subject = NotamSubject.NAVAIDS)
    }

    /**
     * FAA JO 7930.2, Appendix A, NAVAID Conditions. Match the subject of NAV, never
     * a component mentioned later in an ILS outage, an approach or a checkpoint.
     */
    private fun equipment(notice: Notam): String? {
        val code = QCode.of(notice.selectionCode)?.take(3)
        val radioCode = code?.startsWith("QN") == true
        if (code != null && !radioCode && code != "QXX") return null
        val text = notice.text.orEmpty().trim().uppercase().replace(spaces, " ")
            .removePrefix("$location ").removePrefix("(U)").trimStart()
        val nav = text.startsWith("NAV ")
        // A procedure heading such as VOR RWY 31 does not identify a radio outage.
        if (!nav && !radioCode) return null
        val body = text.removePrefix("NAV ").removePrefix("$location ").removePrefix("$stationName ")
        if (airportEquipment.containsMatchIn(body)) return null
        val kind = body.substringBefore(' ')
        when (kind) {
            "VOR", "VOR/DME", "VORTAC", "TACAN", "DME", "VOT", "NDB", "NDB/DME" -> return kind
            "FAN" -> if (body.startsWith("FAN MKR") || body.startsWith("FAN MARKER")) return "FAN MARKER"
        }
        // Fall back to the Q-code only when there is no conflicting station or subject.
        if (nav || body.contains(" NAV ") || NotamSubject.of(kind) != NotamSubject.OTHER) return null
        return when (code) {
            "QNV" -> "VOR"
            "QNM" -> "VOR/DME"
            "QNT" -> "VORTAC"
            "QNN" -> "TACAN"
            "QND" -> "DME"
            "QNB", "QNL" -> "NDB"
            "QNF" -> "FAN MARKER"
            else -> null
        }
    }

    private companion object {
        val spaces = Regex("\\s+")
        val airportEquipment = Regex(
            "^(?:ILS|LOC|GPS|GNSS|WAAS|VOR (?:GND |AIRBORNE )?REC CHECKPOINT)\\b",
        )
    }
}
