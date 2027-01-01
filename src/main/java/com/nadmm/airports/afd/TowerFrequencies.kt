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

internal data class RadioAssignment(val frequency: String, val purpose: String)

internal fun frequencyTitle(service: String) = when (service) {
    "TWR" -> "Tower"
    "GND" -> "Ground"
    else -> service
}

internal data class AirportChannels(
    val tower: String?,
    val ground: String?,
    val atisFrequencies: List<String>,
    val assignments: Map<String, List<RadioAssignment>> = emptyMap(),
) {
    val atis = atisFrequencies.summary()
}

private fun Collection<String>.summary(): String? = when (size) {
    0 -> null
    1 -> first()
    else -> "Multiple"
}

/** Keep ATIS channels for map labels. Only Details needs each channel's published uses. */
internal class TowerFrequencies(private val includeAssignments: Boolean = false) {
    private val services = mutableMapOf<String, MutableMap<String, Set<String>>>()

    fun add(use: String, published: String) {
        val usage = use.trim()
        val service = when (usage.substringBefore(' ')) {
            "LCL/P", "LC/P" -> "TWR"
            "GND/P" -> "GND"
            "ATIS", "D-ATIS" -> "ATIS"
            else -> return
        }
        val frequency = published.channel(allowNav = service == "ATIS") ?: return
        val channels = services.getOrPut(service) { mutableMapOf() }
        val labels = channels[frequency].orEmpty()
        if (includeAssignments) {
            val qualifier = usage.substringAfter(' ', "").trim()
            val note = published.substringAfter(';', "").trim()
            val purpose = listOf(qualifier, note).filter(String::isNotBlank).distinct().joinToString(" ")
            channels[frequency] = if (purpose.isBlank()) labels else labels + frequencyPurpose(purpose)
        } else {
            channels[frequency] = labels
        }
    }

    fun channels(): AirportChannels {
        val assignments = if (includeAssignments) {
            services.filterValues { it.size > 1 }.mapValues { [_, frequencies] ->
                frequencies.toSortedMap().map { [frequency, purposes] ->
                    RadioAssignment(frequency, purposes.joinToString("\n"))
                }
            }
        } else emptyMap()
        return AirportChannels(
            tower = services["TWR"]?.keys?.summary(),
            ground = services["GND"]?.keys?.summary(),
            atisFrequencies = services["ATIS"]?.keys?.sorted().orEmpty(),
            assignments = assignments,
        )
    }

    private fun String.channel(allowNav: Boolean): String? {
        // Some ATIS broadcasts are published on a navigation frequency, e.g. 115.2T.
        val frequency = substringBefore(';').trim()
        val number = if (allowNav) frequency.removeSuffix("T") else frequency
        if (!channel.matches(number)) return null
        val mhz = number.substringBefore('.')
        val band = if (allowNav) 108..136 else 118..136
        if (mhz.toInt() !in band) return null
        return formatChannel(number)
    }

    private companion object {
        val channel = Regex("""[0-9]{3}(?:\.[0-9]{1,3})?""")
    }
}

/** Keep the published decimal digits without rounding through a floating-point value. */
internal fun formatChannel(number: String) =
    number.substringBefore('.') + "." + number.substringAfter('.', "").padEnd(3, '0')

internal fun frequencyPurpose(purpose: String) = when (purpose) {
    "ARR", "ARRIVAL" -> "Arrival"
    "DEP", "DEPART", "DEPARTURE" -> "Departure"
    "ARR/DEP" -> "Arrival and departure"
    "ARR-NE" -> "Arrival · Northeast"
    "ARR-SW" -> "Arrival · Southwest"
    "EAST", "WEST", "NORTH", "SOUTH", "NORTHEAST", "NORTHWEST", "SOUTHEAST", "SOUTHWEST",
    "INNER", "OUTER", "INBOUND", "OUTBOUND", "HELICOPTERS" -> purpose.lowercase().replaceFirstChar(Char::uppercase)
    else -> purpose
}
