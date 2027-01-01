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

package com.nadmm.airports.afd

private val operationalCodes = setOf("E147", "A3", "A24", "A70", "A75", "A82")
private val number = Regex("""\d+""")
private val runwayCode = Regex("""A[2-6]\d[A-Z]?-(.+?)(?:\s+\d+)?""")

// The sequence follows a space. The identifier itself can contain a hyphen, as in H-A.
internal fun runwayRemarkTarget(code: String) = runwayCode.matchEntire(code)?.groupValues?.get(1)

internal class AirportRemarkGroups(
    val operational: List<String>,
    val attendance: List<String>,
    val ownership: List<Pair<String, String>>,
    val additional: List<String>,
)

/** Route the site's RMK records once, preserving source order within each field. */
internal fun airportRemarkGroups(
    rows: List<Pair<String, String>>, tower: List<String> = emptyList(),
): AirportRemarkGroups {
    val operational = mutableListOf<String>()
    val attendance = mutableListOf<String>()
    val ownership = mutableListOf<Pair<String, String>>()
    val additional = mutableListOf<Pair<String, String>>()
    for ([code, raw] in rows) {
        val text = raw.trim()
        if (text.isEmpty()) continue
        when {
            code in operationalCodes -> operational.add(text)
            code in ownershipRemarkCodes -> ownership.add(code to text)
            code.startsWith("A17") -> attendance.add(text)
            code.startsWith("A81") || runwayRemarkTarget(code) != null -> continue
            code == "A5" -> continue // County, excluded from airport remarks.
            else -> {
                // RMK identifiers are 13 characters wide. Sort every numeric part, including A110-2 before A110-10.
                val key = number.replace(code) { it.value.padStart(13, '0') }
                additional.add(key to text)
            }
        }
    }
    operational.addAll(tower)
    return AirportRemarkGroups(
        operational, attendance, ownership,
        additional.filterNot { it.second in operational }.sortedBy { it.first }.map { it.second },
    )
}

internal const val MIN_REMARKS_FOR_FIND = 10

internal data class RemarkMatch(val index: Int, val text: String, val ranges: List<IntRange>)

/** Keep the original row and casing, even if several fields share the same text. */
internal fun matchingRemarks(remarks: List<String>, query: String?): List<RemarkMatch> {
    val term = query.orEmpty().trim()
    val pattern = if (term.isEmpty()) null else Regex(Regex.escape(term), RegexOption.IGNORE_CASE)
    return remarks.mapIndexedNotNull { index, text ->
        val ranges = pattern?.findAll(text)?.map { it.range }?.toList().orEmpty()
        if (pattern != null && ranges.isEmpty()) null else RemarkMatch(index, text, ranges)
    }
}
