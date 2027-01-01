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

import com.nadmm.airports.utils.DataUtils

internal enum class ContactSection(val title: String) {
    AIRPORT("Airport contacts"),
    ATC("Air traffic control"),
    FLIGHT_SERVICE("Flight service"),
    REGIONAL("Regional and national contacts"),
}

internal data class ContactRole(val label: String, val detail: String = "")
internal data class Contact(val roles: List<ContactRole>, val phone: String, val dial: String?)

internal data class Facility(val id: String, val type: String)
internal data class Office(val duty: String, val business: String, val hours: String)

internal fun facilityName(id: String, name: String) = when {
    id.isNotBlank() && name.isNotBlank() -> "$name ($id)"
    else -> name.ifBlank { id }
}

/** The directory uses the same (ID, type) key for both approach and departure. */
internal fun controlFacilities(faa: String, calls: RadioCalls, center: String): Map<Facility, List<String>> {
    val roles = mutableMapOf<Facility, MutableList<String>>()
    fun register(key: Facility, label: String) {
        if (key.id.isBlank()) return
        roles.getOrPut(key) { mutableListOf() }.add(label)
    }
    val tower = if (calls.tower.isBlank()) "$faa ATC office" else "${calls.tower} Tower"
    register(Facility(faa, "ATCT"), tower)
    fun controls(approach: String, departure: String, secondary: Boolean) {
        fun add(name: String, role: String) {
            val [id, type] = DataUtils.getAtcFacilityId(name) ?: return
            val service = if (secondary) "secondary $role" else role
            register(Facility(id, type), "$name $service")
        }
        if (approach == departure) add(approach, "approach and departure")
        else {
            add(approach, "approach")
            add(departure, "departure")
        }
    }
    controls(calls.approach, calls.departure, false)
    controls(calls.secondaryApproach, calls.secondaryDeparture, true)
    register(Facility(center, "ARTCC"), DataUtils.decodeArtcc(center).ifBlank { center })
    return roles
}

private val numericPhone = Regex("""[0-9() .-]+""")

/** Do not turn DSN prefixes, extensions or two alternatives into one long telephone number. */
internal fun dialNumber(phone: String): String? {
    val number = when (val text = phone.trim()) {
        "1-800-WX-BRIEF" -> DataUtils.decodePhoneNumber(text)
        else -> text.removePrefix("C")
    }
    if (!numericPhone.matches(number)) return null
    val digits = number.filter(Char::isDigit)
    if (digits.all { it == '0' }) return null
    return digits.takeIf { it.length == 7 || it.length == 10 || it.length == 11 && it.startsWith('1') }
}

/** Compare published contacts without changing the number shown or sent to the dialer. */
internal fun phoneKey(text: String, dial: String?) = if (dial?.length == 11) dial.drop(1) else dial ?: text

private val fullPhone = Regex("""(?<![0-9])(?:1[ -])?(?:\([0-9]{3}\) ?|[0-9]{3}[ -])[0-9]{3}[ -] ?[0-9]{4}(?![0-9])""")
private val clearanceOffice = Regex("""FOR CD (WHEN ATCT (?:IS )?CLSD,? )?CTC ([A-Z0-9 .'-]+) (APCH|ARTCC|CERAP|ATCT|TWR) AT""")

/** Preserve the complete clearance instruction, including any after-hours conditions. */
internal class ClearanceInstruction(val text: String) {
    val phones = fullPhone.findAll(text).map { it.value }.distinctBy(::dialNumber).toList()
    val contact = phones.singleOrNull()?.let(::simpleContact)

    // Only replace a complete, unambiguous instruction. Keep conditional alternatives verbatim.
    private fun simpleContact(phone: String): Contact? {
        val instruction = text.trimEnd('.')
        if (!instruction.endsWith(phone)) return null
        val match = clearanceOffice.matchEntire(instruction.removeSuffix(phone).trimEnd()) ?: return null
        val [condition, facility, service] = match.destructured
        val name = facility.split(' ').joinToString(" ") { word ->
            if (word.length <= 3) word else word.lowercase().replaceFirstChar(Char::uppercase)
        }
        val label = when (service) {
            "APCH" -> "$name Approach"
            "ATCT", "TWR" -> "$name Tower"
            else -> "$name $service"
        }
        val detail = if (condition.isBlank()) "" else "When tower is closed"
        return Contact(listOf(ContactRole(label, detail)), phone, dialNumber(phone))
    }
}

/** Consolidate shared numbers in their first section, retaining every published role and office. */
internal class Contacts {
    private val numbers = linkedMapOf<String, Pair<ContactSection, Contact>>()

    fun add(section: ContactSection, label: String, phone: String, detail: String = "") {
        val text = phone.trim().ifEmpty { return }
        val dial = dialNumber(text)
        val key = phoneKey(text, dial)
        val role = ContactRole(label, detail)
        val previous = numbers[key]
        numbers[key] = if (previous == null) {
            section to Contact(listOf(role), text, dial)
        } else {
            val [original, contact] = previous
            original to contact.copy(roles = (contact.roles + role).distinct())
        }
    }

    fun office(section: ContactSection, label: String, phones: Office) {
        add(section, label, phones.duty, "Duty office")
        val business = listOf("Business office", phones.hours).filter(String::isNotBlank).joinToString(" · ")
        add(section, label, phones.business, business)
    }

    fun flightService(id: String, name: String, local: String, tollFree: String) {
        val station = facilityName(id, name)
        if (station.isNotBlank() && local.isBlank() && tollFree.isBlank()) {
            numbers["FSS"] = ContactSection.FLIGHT_SERVICE to Contact(listOf(ContactRole(station)), "", null)
        }
        flightServicePhones(local, tollFree, station.ifBlank { "Flight service" })
    }

    /** Airport Services shows the station once above the numbers. Communications includes it in each role. */
    fun flightServicePhones(local: String, tollFree: String, station: String? = null) {
        fun phone(value: String, detail: String) {
            if (station == null) add(ContactSection.FLIGHT_SERVICE, detail.ifBlank { "Phone" }, value)
            else add(ContactSection.FLIGHT_SERVICE, station, value, detail)
        }
        phone(local, "Local office")
        // Some Alaska records contain a local dialing code in the toll-free field.
        phone(tollFree, if (tollFree.startsWith("L")) "" else "Toll-free")
    }

    fun specialServices(state: String, region: String) {
        // FAA Chart Supplement, FAA Telephone Numbers, FSS Telephone Numbers (29 Oct 2026).
        if (state.isBlank() || state == "AK") return
        if (region == "AEA") {
            add(ContactSection.REGIONAL, "Washington FRZ flight plans", "703-771-3476", "Washington ARTCC flight data")
        }
        add(ContactSection.REGIONAL, "Medevac flights only", "1-877-543-4733")
    }

    fun groups() = numbers.values.groupBy({ it.first }, { it.second })
}
