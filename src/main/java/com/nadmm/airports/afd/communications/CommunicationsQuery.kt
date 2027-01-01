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

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.nadmm.airports.afd.AirportOverview
import com.nadmm.airports.afd.airportCenters
import com.nadmm.airports.afd.airportSummary
import com.nadmm.airports.data.DatabaseManager.Aff1
import com.nadmm.airports.data.DatabaseManager.Aff3
import com.nadmm.airports.data.DatabaseManager.Aff4
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.AtcPhones
import com.nadmm.airports.data.DatabaseManager.Remarks
import com.nadmm.airports.data.DatabaseManager.Tower1
import com.nadmm.airports.data.DatabaseManager.Tower2
import com.nadmm.airports.data.DatabaseManager.Tower3
import com.nadmm.airports.data.DatabaseManager.Tower4
import com.nadmm.airports.data.DatabaseManager.Tower6
import com.nadmm.airports.data.DatabaseManager.Tower7
import com.nadmm.airports.data.DatabaseManager.Tower9
import com.nadmm.airports.utils.DataUtils

internal class Communications(
    val overview: AirportOverview,
    val frequencies: Map<FrequencySection, List<FrequencyGroup>>,
    val hours: List<ServiceHours>,
    val remarks: List<String>,
    val contacts: Map<ContactSection, List<Contact>>,
    val clearance: List<ClearanceInstruction>,
) {
    val hasFrequencies = frequencies.isNotEmpty() || hours.isNotEmpty() || remarks.isNotEmpty()
    val hasContacts = contacts.isNotEmpty() || clearance.isNotEmpty()
}

private fun Cursor.text(field: String) = getString(getColumnIndexOrThrow(field)).orEmpty().trim()

private fun Cursor.radioCalls(): RadioCalls {
    // Older FADDS catalogs have only one radio call for each service.
    fun optional(field: String) = getColumnIndex(field).takeIf { it >= 0 }?.let(::getString).orEmpty().trim()
    return RadioCalls(
        text(Tower1.RADIO_CALL_TOWER),
        optional(Tower1.RADIO_CALL_APCH_PRIMARY).ifBlank { optional(Tower1.RADIO_CALL_APCH) },
        optional(Tower1.RADIO_CALL_DEP_PRIMARY).ifBlank { optional(Tower1.RADIO_CALL_DEP) },
        optional(Tower1.RADIO_CALL_APCH_SECONDARY), optional(Tower1.RADIO_CALL_DEP_SECONDARY),
    )
}

/** Read every publication on the IO dispatcher. No cursors or database handles escape into the UI. */
internal fun SQLiteDatabase.communications(row: Cursor): Communications {
    val overview = row.airportSummary()
    val airport = overview.airport
    val faa = airport.faa
    val site = airport.siteNumber
    val region = row.text(Airports.REGION_CODE)
    val frequencies = Frequencies(airport.tower == "Y")
    val contacts = Contacts()
    val hours = mutableListOf<ServiceHours>()
    val remarks = mutableListOf<String>()
    val clearance = mutableListOf<ClearanceInstruction>()

    fun read(table: String, key: String, value: String, order: String? = null, action: Cursor.() -> Unit) {
        if (value.isBlank()) return
        query(table, null, "$key = ?", arrayOf(value), null, null, order).use { cursor ->
            while (cursor.moveToNext()) cursor.action()
        }
    }

    var calls = RadioCalls()
    read(Tower1.TABLE_NAME, Tower1.SITE_NUMBER, site) { calls = radioCalls() }
    frequencies.add("CTAF", airport.ctaf)
    frequencies.add("UNICOM", airport.unicom)
    read(Tower3.TABLE_NAME, Tower3.FACILITY_ID, faa) {
        frequencies.add(text(Tower3.MASTER_AIRPORT_FREQ_USE), text(Tower3.MASTER_AIRPORT_FREQ), calls)
    }
    // Standalone TRACONs have blank master site numbers. Join them by facility ID.
    val satellites = "${Tower7.TABLE_NAME} s LEFT JOIN ${Tower1.TABLE_NAME} m " +
        "ON s.${Tower7.FACILITY_ID} = m.${Tower1.FACILITY_ID}"
    read(satellites, "s.${Tower7.SATELLITE_AIRPORT_SITE_NUMBER}", site) {
        val master = radioCalls()
        frequencies.add(
            text(Tower7.SATELLITE_AIRPORT_FREQ_USE), text(Tower7.SATELLITE_AIRPORT_FREQ),
            master.copy(
                tower = master.tower.ifBlank { calls.tower },
                approach = master.approach.ifBlank { calls.approach },
                departure = master.departure.ifBlank { calls.departure },
            ),
        )
    }
    readCenters(faa, frequencies)
    read(Tower2.TABLE_NAME, Tower2.FACILITY_ID, faa) {
        fun addHours(service: String, field: String) {
            val value = text(field)
            if (value.isNotBlank()) hours += ServiceHours(service, value)
        }
        addHours("Control tower", Tower2.CONTROL_TOWER_HOURS)
        addHours("Primary approach", Tower2.PRIMARY_APPROACH_HOURS)
        addHours("Secondary approach", Tower2.SECONDARY_APPROACH_HOURS)
        addHours("Primary departure", Tower2.PRIMARY_DEPARTURE_HOURS)
        addHours("Secondary departure", Tower2.SECONDARY_DEPARTURE_HOURS)
    }
    fun readClearance(text: String) {
        if (" CD " !in " $text " && "CLNC DEL" !in text) return
        val instruction = ClearanceInstruction(text)
        if (instruction.phones.isNotEmpty()) clearance += instruction
        else if (text !in remarks) remarks += text
    }
    read(Tower6.TABLE_NAME, Tower6.FACILITY_ID, faa, Tower6.ELEMENT_NUMBER) {
        val text = text(Tower6.REMARK_TEXT)
        if (text.isNotBlank()) {
            remarks += text
            readClearance(text)
        }
    }
    val services = mutableListOf<String>()
    read(Tower4.TABLE_NAME, Tower4.FACILITY_ID, faa) {
        text(Tower4.MASTER_AIRPORT_SERVICES).takeIf(String::isNotBlank)?.let(services::add)
    }
    if (services.isNotEmpty()) remarks += "Services to satellite airports · " + services.distinct().joinToString(", ")

    contacts.add(ContactSection.AIRPORT, "Manager", row.text(Airports.MANAGER_PHONE))
    contacts.add(ContactSection.AIRPORT, "Owner", row.text(Airports.OWNER_PHONE))
    val control = controlFacilities(faa, calls, row.airportCenters().contactId)
    for ([key, labels] in control) contacts.readOffice(this, key, labels, ContactSection.ATC)
    read(Tower9.TABLE_NAME, Tower9.FACILITY_ID, faa, Tower9.ATIS_SERIAL_NO) {
        val purpose = text(Tower9.ATIS_PURPOSE)
        val service = purpose.ifBlank { "ATIS" }
        val schedule = text(Tower9.ATIS_HOURS)
        val phone = text(Tower9.ATIS_PHONE)
        if (schedule.isNotBlank()) hours += ServiceHours(service, schedule)
        contacts.add(ContactSection.ATC, service, phone)
        if (purpose.isNotBlank() && schedule.isBlank() && phone.isBlank()) remarks += purpose
    }
    // Keep the airport's conditions and alternatives with the number, including after-hours instructions.
    read(Remarks.TABLE_NAME, Remarks.SITE_NUMBER, site) { readClearance(text(Remarks.REMARK_TEXT)) }
    contacts.flightService(
        row.text(Airports.FSS_ID), row.text(Airports.FSS_NAME),
        row.text(Airports.FSS_LOCAL_PHONE), row.text(Airports.FSS_TOLLFREE_PHONE),
    )
    val regionName = DataUtils.decodeFaaRegion(region).ifBlank { region }
    contacts.readOffice(this, Facility(region, "REGION"), listOf("$regionName region"), ContactSection.REGIONAL)
    contacts.readOffice(this, Facility("MAIN", "MAIN"), listOf("Command center"), ContactSection.REGIONAL)
    contacts.specialServices(row.text(Airports.ASSOC_STATE), region)

    return Communications(
        overview, frequencies.groups(), hours.distinct(), remarks.distinct(),
        contacts.groups(), clearance.distinctBy { it.text },
    )
}

// An RCAG can use the same frequency as another site. Match all four keys before attaching a note.
private fun SQLiteDatabase.readCenters(faa: String, frequencies: Frequencies) {
    if (faa.isBlank()) return
    val sql = """
        SELECT a.*, f.${Aff1.ARTCC_NAME}, r.${Aff4.REMARK_TEXT}
          FROM ${Aff3.TABLE_NAME} a
          LEFT JOIN ${Aff1.TABLE_NAME} f USING (${Aff3.ARTCC_ID}, ${Aff3.SITE_LOCATION}, ${Aff3.FACILITY_TYPE})
          LEFT JOIN ${Aff4.TABLE_NAME} r ON a.${Aff3.ARTCC_ID} = r.${Aff4.ARTCC_ID}
              AND a.${Aff3.SITE_LOCATION} = r.${Aff4.SITE_LOCATION}
              AND a.${Aff3.FACILITY_TYPE} = r.${Aff4.FACILITY_TYPE}
              AND a.${Aff3.SITE_FREQUENCY} = r.${Aff4.REMARK_FREQUENCY}
         WHERE a.${Aff3.IFR_FACILITY_ID} = ?
         ORDER BY a._id, r.${Aff4.REMARKS_ELEMENT_NO}
    """.trimIndent()
    rawQuery(sql, arrayOf(faa)).use { row ->
        while (row.moveToNext()) {
            frequencies.addCenter(
                id = row.text(Aff3.ARTCC_ID), name = row.text(Aff1.ARTCC_NAME),
                published = row.text(Aff3.SITE_FREQUENCY), site = row.text(Aff3.SITE_LOCATION),
                type = row.text(Aff3.FACILITY_TYPE), altitude = row.text(Aff3.FREQ_ALTITUDE),
                // The loader's legacy FREQ_USAGE_NAME column includes the AFF3 charted flag in column 78.
                uncharted = row.text(Aff3.FREQ_USAGE_NAME) == "N", remark = row.text(Aff4.REMARK_TEXT),
            )
        }
    }
}

private fun Contacts.readOffice(db: SQLiteDatabase, key: Facility, labels: List<String>, section: ContactSection) {
    if (key.id.isBlank()) return
    db.query(
        AtcPhones.TABLE_NAME, null, "${AtcPhones.FACILITY_ID} = ? AND ${AtcPhones.FACILITY_TYPE} = ?",
        arrayOf(key.id, key.type), null, null, null,
    ).use { phone ->
        while (phone.moveToNext()) {
            val numbers = Office(
                phone.text(AtcPhones.DUTY_OFFICE_PHONE), phone.text(AtcPhones.BUSINESS_PHONE),
                phone.text(AtcPhones.BUSINESS_HOURS),
            )
            for (label in labels) office(section, label, numbers)
        }
    }
}
