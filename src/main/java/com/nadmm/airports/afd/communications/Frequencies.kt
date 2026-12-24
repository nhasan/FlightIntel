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

package com.nadmm.airports.afd.communications

import com.nadmm.airports.afd.RadioAssignment
import com.nadmm.airports.afd.formatChannel
import com.nadmm.airports.afd.frequencyPurpose
import com.nadmm.airports.utils.DataUtils

internal data class RadioCalls(
    val tower: String = "",
    val approach: String = "",
    val departure: String = "",
    val secondaryApproach: String = "",
    val secondaryDeparture: String = "",
)

internal enum class FrequencySection(val title: String) {
    LOCAL("Local frequencies"),
    APPROACH("Approach and departure"),
    CENTER("Center frequencies"),
    EMERGENCY("Emergency"),
    AIRSPACE("Airspace and radar"),
    ADDITIONAL("Additional frequencies"),
    UHF("UHF"),
}

internal data class FrequencyGroup(
    val label: String, val facility: String, val assignments: List<RadioAssignment>,
)

private data class Service(val section: FrequencySection, val label: String, val facility: String)
private enum class Priority { PRIMARY, NORMAL, SECONDARY }

private val channel = Regex("""([0-9]{2,3}(?:\.[0-9]{1,3})?)([A-Za-z]*)""")
private class Channel(raw: String) {
    private val match = channel.matchEntire(raw)
    val frequency = if (match == null) raw else formatChannel(match.groupValues[1]) + match.groupValues[2]
    val number = match?.groupValues?.get(1)?.toDoubleOrNull()
    val uhf = number != null && number >= 225 && number < 400
}

private data class Entry(
    val service: Service, val channel: Channel, val purpose: String, val priority: Priority,
) {
    val frequency get() = channel.frequency
}

private fun details(vararg parts: String) = parts.filter(String::isNotBlank).distinct().joinToString(" · ")

private val towerOrder = listOf("TWR", "GND", "ATIS", "D-ATIS", "Clearance", "Ramp", "CTAF", "CTAF / UNICOM", "UNICOM")
private val fieldOrder = listOf("CTAF", "CTAF / UNICOM", "UNICOM", "ATIS", "D-ATIS", "Clearance", "Ramp", "TWR", "GND")

/** The complete directory includes secondary, receive/transmit-only and non-VHF channels. */
internal class Frequencies(private val towered: Boolean) {
    private val entries = mutableListOf<Entry>()

    fun add(use: String, published: String, calls: RadioCalls = RadioCalls()) {
        val code = use.trim()
        val channel = Channel(published.substringBefore(';').trim().ifEmpty { return })
        val note = frequencyPurpose(published.substringAfter(';', "").trim())
        val service = code.substringBefore(' ')
        val priority = when {
            service.endsWith("/P") -> Priority.PRIMARY
            service.endsWith("/S") || code in listOf("CLASS B/S", "CLASS C/S") -> Priority.SECONDARY
            else -> Priority.NORMAL
        }

        fun record(
            section: FrequencySection, label: String, facility: String = "", purpose: String = "",
        ) {
            val group = when {
                section == FrequencySection.EMERGENCY -> section
                channel.uhf -> FrequencySection.UHF
                section == FrequencySection.APPROACH && priority == Priority.SECONDARY -> FrequencySection.ADDITIONAL
                else -> section
            }
            entries += Entry(Service(group, label, facility), channel, details(purpose, note), priority)
        }

        val qualifier = code.substringAfter(' ', "")
        val approach = calls.approach
        val departure = calls.departure
        when (service) {
            "LCL/P", "LC/P", "LCL/S", "LC/S", "LCL" ->
                record(FrequencySection.LOCAL, "TWR", calls.tower, qualifier)
            "GND/P", "GND/S", "GND" -> record(FrequencySection.LOCAL, "GND", calls.tower, qualifier)
            "ATIS", "D-ATIS", "CTAF", "UNICOM" ->
                record(FrequencySection.LOCAL, service, purpose = frequencyPurpose(qualifier))
            "CD/P", "CD/S", "CD", "CLNC" -> record(FrequencySection.LOCAL, "Clearance", purpose = when (qualifier) {
                "PRE TAXI CLNC" -> "Pre-taxi"
                "PRE DEP CLNC" -> "Pre-departure"
                else -> qualifier
            })
            "RAMP" -> record(FrequencySection.LOCAL, "Ramp", purpose = qualifier.removePrefix("CTL").trim())
            "EMERG", "EMERGENCY" -> {
                val band = when {
                    channel.uhf -> "UHF"
                    channel.number != null && channel.number >= 30 && channel.number < 225 -> "VHF"
                    else -> "Other"
                }
                record(FrequencySection.EMERGENCY, band, purpose = qualifier)
            }
            "APCH", "APCH/P", "APCH/S", "APCH/DEP/P" -> {
                val both = code.startsWith("APCH/DEP/") || qualifier.substringBefore(' ') in setOf("DEP/P", "DEP/S", "DEP")
                val extra = if (both && qualifier.startsWith("DEP")) qualifier.substringAfter(' ', "") else qualifier
                if (both && approach == departure && approach.isNotBlank()) {
                    record(FrequencySection.APPROACH, approach, purpose = details("Approach and departure", extra))
                } else {
                    record(FrequencySection.APPROACH, "Approach", approach, extra)
                    if (both) record(FrequencySection.APPROACH, "Departure", departure, extra)
                }
            }
            "DEP", "DEP/P", "DEP/S" -> {
                record(FrequencySection.APPROACH, "Departure", departure, qualifier)
            }
            "ARR", "ARRIVAL" -> record(FrequencySection.APPROACH, "Arrival", approach, qualifier)
            else -> when (code) {
                "CLASS B", "CLASS C", "CLASS B/S", "CLASS C/S" ->
                    record(FrequencySection.AIRSPACE, "Class " + code.substringAfter(' ').substringBefore('/'))
                "RADAR", "RDR" -> record(FrequencySection.AIRSPACE, "Radar")
                "TRSA", "ASR", "PAR", "ASR/PAR", "PAR/P", "PAR/S", "PRM" ->
                    record(FrequencySection.AIRSPACE, code.removeSuffix("/P").removeSuffix("/S"))
                "VFR ADZY", "VFR-ADV" -> record(FrequencySection.ADDITIONAL, "VFR advisory")
                "SFA" -> record(FrequencySection.ADDITIONAL, "Single frequency approach")
                else -> {
                    // Retain names of published routes and unknown uses, including embedded abbreviations.
                    val label = when (code.substringAfterLast(' ')) {
                        "STAR" -> "STAR"
                        "DP" -> "DP"
                        else -> code.ifBlank { "Other" }
                    }
                    record(FrequencySection.ADDITIONAL, label, purpose = code.removeSuffix(label).trim())
                }
            }
        }
    }

    fun addCenter(
        id: String, published: String, site: String, type: String, altitude: String,
        name: String = "", uncharted: Boolean = false, remark: String = "",
    ) {
        val label = DataUtils.decodeArtcc(id).ifBlank { name.ifBlank { id.ifBlank { "Center" } } }
        val location = listOf(site, type).filter(String::isNotBlank).joinToString(" ")
        val band = altitude.takeIf(String::isNotBlank)?.let { "$it altitude" }.orEmpty()
        val use = details(location, band, if (uncharted) "Uncharted" else "", published.substringAfter(';', "").trim(), remark)
        val channel = Channel(published.substringBefore(';').trim().ifEmpty { return })
        val section = if (channel.uhf) FrequencySection.UHF else FrequencySection.CENTER
        entries += Entry(Service(section, label, ""), channel, use, Priority.NORMAL)
    }

    fun groups(): Map<FrequencySection, List<FrequencyGroup>> {
        val order = if (towered) towerOrder else fieldOrder
        val services = entries.groupBy { it.service }.toMutableMap()
        combineSharedChannels(services)
        return services.keys.sortedWith(
            compareBy<Service> { it.label == "UHF" }
                .thenBy { order.indexOf(it.label).takeIf { index -> index >= 0 } ?: order.size }
                .thenBy { it.label }.thenBy { it.facility },
        ).groupBy({ it.section }) { service ->
            val rows = services.getValue(service)
            val showPrimary = rows.any { it.priority == Priority.SECONDARY } ||
                service.section == FrequencySection.APPROACH && service.label in listOf("Approach", "Departure")
            val byPriority = compareBy<Entry>({ it.priority }, { it.channel.number ?: Double.MAX_VALUE }, { it.frequency })
            val assignments = rows.sortedWith(byPriority)
                .groupBy { it.frequency }.map { [frequency, uses] ->
                    val purposes = uses.map { entry ->
                        val priority = when (entry.priority) {
                            Priority.PRIMARY -> if (showPrimary) "Primary" else ""
                            Priority.SECONDARY -> "Secondary"
                            Priority.NORMAL -> ""
                        }
                        details(priority, entry.purpose)
                    }.filter(String::isNotBlank).distinct()
                    RadioAssignment(frequency, purposes.joinToString("\n"))
                }
            FrequencyGroup(service.label, service.facility, assignments)
        }
    }

    /** Only fold simple aliases. A clearance with its own restriction needs its own row. */
    private fun combineSharedChannels(services: MutableMap<Service, List<Entry>>) {
        fun local(label: String) = services.keys.singleOrNull { it.section == FrequencySection.LOCAL && it.label == label }
        val ctaf = local("CTAF")
        val unicom = local("UNICOM")
        val shared = services[ctaf]?.singleOrNull()?.frequency
        if (ctaf != null && unicom != null && shared != null && shared == services[unicom]?.singleOrNull()?.frequency) {
            services[ctaf.copy(label = "CTAF / UNICOM")] = services.getValue(ctaf) + services.getValue(unicom)
            services.remove(ctaf)
            services.remove(unicom)
        }
        fun alias(primary: String, secondary: String, text: String) {
            val key = local(primary) ?: return
            val other = local(secondary) ?: return
            val additional = services.getValue(other).singleOrNull() ?: return
            if (additional.purpose.isNotBlank() || additional.priority == Priority.SECONDARY) return
            val rows = services.getValue(key)
            if (rows.none { it.frequency == additional.frequency }) return
            services[key] = rows + additional.copy(purpose = text, priority = Priority.NORMAL)
            services.remove(other)
        }
        alias("TWR", "CTAF", "Also CTAF")
        alias("GND", "Clearance", "Also clearance")
    }
}
