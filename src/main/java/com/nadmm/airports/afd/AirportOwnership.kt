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

import com.nadmm.airports.afd.communications.dialNumber
import com.nadmm.airports.afd.communications.phoneKey
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.utils.DataUtils

private val ownerCodes = setOf("A11", "A12", "A12A", "A13")
private val managerCodes = setOf("A14", "A15", "A15A", "A16")
internal val ownershipRemarkCodes = ownerCodes + managerCodes

internal class AirportOwnership(
    val summary: String,
    val contacts: List<AirportContact>,
    val shared: AirportContact? = null,
)

internal data class AirportContact(
    val role: String,
    val name: String = "",
    val street: String = "",
    val locality: String = "",
    val phone: String = "",
    val remarks: List<String> = emptyList(),
) {
    val dial = dialNumber(phone)
    val address = listOf(street, locality).filter(String::isNotEmpty).joinToString("\n")
    val hasContent = name.isNotEmpty() || address.isNotEmpty() || phone.isNotEmpty() || remarks.isNotEmpty()
}

internal fun airportOwnership(
    remarks: List<Pair<String, String>>,
    text: (String) -> String,
): AirportOwnership {
    val summary = listOf(
        DataUtils.decodeOwnershipType(text(Airports.OWNERSHIP_TYPE)),
        DataUtils.decodeFacilityUse(text(Airports.FACILITY_USE)),
    ).filter(String::isNotEmpty).joinToString(" · ")

    fun notes(codes: Set<String>) = remarks.mapNotNull { [code, note] ->
        note.trim().takeIf { code in codes && it.isNotEmpty() }
    }
    val manager = AirportContact(
        "Manager", text(Airports.MANAGER_NAME), text(Airports.MANAGER_ADDRESS),
        text(Airports.MANAGER_CITY_STATE_ZIP), text(Airports.MANAGER_PHONE), notes(managerCodes),
    )
    val owner = AirportContact(
        "Owner", text(Airports.OWNER_NAME), text(Airports.OWNER_ADDRESS),
        text(Airports.OWNER_CITY_STATE_ZIP), text(Airports.OWNER_PHONE), notes(ownerCodes),
    )

    // A matching town or street alone does not establish a shared mailing address.
    val sameAddress = manager.street.isNotEmpty() && manager.locality.isNotEmpty() &&
        manager.street == owner.street && manager.locality == owner.locality
    val samePhone = manager.phone.isNotEmpty() &&
        phoneKey(manager.phone, manager.dial) == phoneKey(owner.phone, owner.dial)
    if (sameAddress && samePhone && manager.name.isNotEmpty() && manager.name == owner.name) {
        val notes = manager.remarks.map { "Manager · $it" } + owner.remarks.map { "Owner · $it" }
        return AirportOwnership(summary, listOf(manager.copy(role = "Manager and owner", remarks = notes)))
    }

    val shared = when {
        sameAddress && samePhone -> AirportContact(
            "Shared contact", street = manager.street, locality = manager.locality, phone = manager.phone,
        )
        sameAddress -> AirportContact("Shared address", street = manager.street, locality = manager.locality)
        samePhone -> AirportContact("Shared phone", phone = manager.phone)
        else -> null
    }
    fun separate(contact: AirportContact) = contact.copy(
        street = if (sameAddress) "" else contact.street,
        locality = if (sameAddress) "" else contact.locality,
        phone = if (samePhone) "" else contact.phone,
    ).takeIf { it.hasContent }

    return AirportOwnership(summary, listOfNotNull(separate(manager), separate(owner)), shared)
}
