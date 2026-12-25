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

import com.nadmm.airports.afd.communications.Contact
import com.nadmm.airports.afd.communications.ContactSection
import com.nadmm.airports.afd.communications.Contacts
import com.nadmm.airports.afd.communications.facilityName
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.utils.DataUtils

internal class AirportServices(
    val facilities: List<AirportFact>,
    val additional: List<String>,
    val region: String,
    val center: String,
    val notamFacility: String,
    val notamD: String,
    val station: String,
    val phones: List<Contact>,
) {
    val hasFaa = region.isNotBlank() || center.isNotBlank() || notamFacility.isNotBlank() || notamD.isNotBlank()
}

internal fun AirportListDataModel.services(text: (String) -> String): AirportServices {
    val region = text(Airports.REGION_CODE)
    val contacts = Contacts().apply {
        flightServicePhones(text(Airports.FSS_LOCAL_PHONE), text(Airports.FSS_TOLLFREE_PHONE))
    }
    return AirportServices(
        facilities = serviceFacts(text),
        additional = DataUtils.decodeServices(text(Airports.OTHER_SERVICES)).filter(String::isNotBlank).distinct(),
        region = DataUtils.decodeFaaRegion(region).ifBlank { region },
        center = facilityName(text(Airports.BOUNDARY_ARTCC_ID), text(Airports.BOUNDARY_ARTCC_NAME)),
        notamFacility = text(Airports.NOTAM_FACILITY_ID),
        notamD = when (text(Airports.NOTAM_D_AVAILABLE)) {
            "Y" -> "Yes"
            "N" -> "No"
            else -> ""
        },
        station = facilityName(text(Airports.FSS_ID), text(Airports.FSS_NAME)),
        phones = contacts.groups()[ContactSection.FLIGHT_SERVICE].orEmpty(),
    )
}

internal fun AirportListDataModel.serviceFacts(text: (String) -> String) = buildList {
    add(AirportFact("Fuel", DataUtils.decodeFuelTypes(fuel).ifBlank { "None listed" }))
    add(AirportFact("Airframe repair", text(Airports.AIRFRAME_REPAIR_SERVICE).ifBlank { "None listed" }))
    add(AirportFact("Powerplant repair", text(Airports.POWER_PLANT_REPAIR_SERVICE).ifBlank { "None listed" }))

    val storage = DataUtils.decodeStorage(text(Airports.STORAGE_FACILITY)).filter(String::isNotBlank).distinct()
    if (storage.isNotEmpty()) add(AirportFact("Storage", storage.joinToString()))

    fun oxygen(label: String, column: String) {
        val pressure = when (text(column)) {
            "HIGH" -> "High"
            "LOW" -> "Low"
            "HIGH/LOW" -> "High and low"
            else -> return
        }
        add(AirportFact(label, pressure))
    }
    oxygen("Bottled oxygen", Airports.BOTTLED_O2_AVAILABLE)
    oxygen("Bulk oxygen", Airports.BULK_O2_AVAILABLE)
}
