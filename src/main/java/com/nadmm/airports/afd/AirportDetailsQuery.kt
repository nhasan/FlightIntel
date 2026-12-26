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

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.location.Location
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Attendance
import com.nadmm.airports.data.DatabaseManager.Dafd
import com.nadmm.airports.data.DatabaseManager.DafdCycle
import com.nadmm.airports.data.DatabaseManager.Dtpp
import com.nadmm.airports.data.DatabaseManager.Remarks
import com.nadmm.airports.data.DatabaseManager.Runways
import com.nadmm.airports.data.DatabaseManager.Tower1
import com.nadmm.airports.data.DatabaseManager.Tower3
import com.nadmm.airports.data.DatabaseManager.Tower5
import com.nadmm.airports.data.DatabaseManager.Tower6
import com.nadmm.airports.data.DatabaseManager.Tower7
import com.nadmm.airports.data.DatabaseManager.Tower8
import com.nadmm.airports.utils.ClassBUtils
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.utils.TimeUtils
import com.nadmm.airports.wx.WeatherStation
import com.nadmm.airports.wx.utils.NearbyWxCursor
import com.nadmm.airports.wx.utils.weatherStations
import java.time.DateTimeException
import java.time.ZoneId
import java.util.TimeZone

internal class AirportWeather(stations: List<WeatherStation>) {
    // NearbyWxCursor supplies the airport-relative order. Leave the full Nearby Weather query alone.
    val preview = stations.take(3)
    val hasMore = stations.size > preview.size
}

internal sealed interface AirportDetailsState {
    data object Loading : AirportDetailsState
    data object Unavailable : AirportDetailsState
}

internal class AirportField(
    val overview: AirportOverview,
    val location: Location,
    val declination: Float,
)

internal class AirportDetailsData(
    val field: AirportField,
    val zone: ZoneId?,
    val weather: AirportWeather,
    val remarks: List<String>,
    val radius: Int,
    val homeCode: String,
    val home: AirportHome,
    val publications: List<AirportLink>,
    val fssOutlets: List<FssOutlet>?,
    val operations: List<AirportFact>,
    val attendance: AirportAttendance,
    val services: AirportServices,
    val ownership: AirportOwnership,
) : AirportDetailsState {
    val overview get() = field.overview
    val location get() = field.location
    val declination get() = field.declination
}

/** Also used when Android restores a runway before its parent screen has loaded. */
internal fun SQLiteDatabase.airportField(row: Cursor): AirportField {
    val field = AirportRowReader(row).read()
    val site = field.siteNumber
    val faa = field.faa
    val location = Location("").apply {
        latitude = field.latitude ?: 0.0
        longitude = field.longitude ?: 0.0
        altitude = field.elevation?.toDouble() ?: 0.0
    }
    val declination = GeoUtils.getMagneticDeclination(location)
    val airport = field.copy(
        channels = airportChannels(faa),
        state = field.state.ifBlank { row.text(Airports.ASSOC_COUNTY) },
    )
    val [pads, runways] = landingAreas(site, declination).partition { it.helipad }
    val overview = AirportOverview(
        airport, row.text(Airports.PATTERN_ALTITUDE_AGL).toIntOrNull(),
        airportCycleEnd(row.text(Airports.EFFECTIVE_DATE)), runways, pads,
    )
    return AirportField(overview, location, declination)
}

/** Read all reference information before the airport cursor leaves the IO dispatcher. */
internal fun SQLiteDatabase.airportDetails(
    row: Cursor, radius: Int, home: String, procedures: SQLiteDatabase, supplement: SQLiteDatabase,
): AirportDetailsData {
    val field = airportField(row)
    (val overview, val location, val declination) = field
    val airport = overview.airport
    (val siteNumber, val faa) = airport
    val zone = try {
        ZoneId.of(row.text(Airports.TIMEZONE_ID))
    } catch (_: DateTimeException) {
        null
    }
    return AirportDetailsData(
        field, zone,
        weather = AirportWeather(NearbyWxCursor(this, location, radius).weatherStations(includeAlternate = true)),
        remarks = airportRemarks(siteNumber, faa),
        radius = radius,
        homeCode = home,
        home = homeAirport(home, airport, declination),
        publications = airport.publications(
            supplement.supplementCycle(), supplement.supplementPage(faa), procedures.hasProcedures(faa),
            row.text(Airports.SECTIONAL_CHART), nearbyClassB(location),
        ),
        fssOutlets = nearbyFssOutlets(field, radius),
        operations = airport.operationFacts(
            zone?.let { TimeUtils.getTimeZoneAsString(TimeZone.getTimeZone(it)) },
            airspace(faa), towerRadar(faa), declination, row::text,
        ),
        attendance = airportAttendance(siteNumber),
        services = airport.services(row::text),
        ownership = airportOwnership(ownershipRemarks(siteNumber), row::text),
    )
}

private fun SQLiteDatabase.airspace(faa: String) = query(
    Tower8.TABLE_NAME, arrayOf(Tower8.AIRSPACE_TYPES, Tower8.AIRSPACE_HOURS),
    "${Tower8.FACILITY_ID} = ?", arrayOf(faa), null, null, null,
).use { cursor ->
    if (!cursor.moveToFirst()) return@use null
    val classes = DataUtils.decodeAirspace(cursor.getString(0).orEmpty())
    val hours = cursor.getString(1).orEmpty().trim()
    when {
        classes.isNotEmpty() -> AirportFact("Airspace", classes, hours)
        hours.isNotEmpty() -> AirportFact("Airspace", hours)
        else -> null
    }
}

private fun SQLiteDatabase.towerRadar(faa: String) = query(
    Tower5.TABLE_NAME, Array(4) { "TOWER_RADAR_TYPE_${it + 1}" },
    "${Tower5.FACILITY_ID} = ?", arrayOf(faa), null, null, null,
).use { cursor ->
    if (!cursor.moveToFirst()) ""
    else (0..3).mapNotNull { cursor.getString(it) }.filter(String::isNotBlank).distinct().joinToString()
}

private fun SQLiteDatabase.nearbyClassB(location: Location): List<String> {
    val selection = " AND ${Airports.FAA_CODE} IN (${ClassBUtils.classBFacilityList})"
    return NearbyAirportsCursor(this, location, 50, selection).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(cursor.text(Airports.FAA_CODE))
        }
    }
}

private fun SQLiteDatabase.supplementCycle() = query(
    DafdCycle.TABLE_NAME, arrayOf(DafdCycle.AFD_CYCLE), null, null, null, null, null,
).use { if (it.moveToFirst()) it.getString(0) else null }

private fun SQLiteDatabase.supplementPage(faa: String) = query(
    Dafd.TABLE_NAME, arrayOf(Dafd.PDF_NAME), "${Dafd.FAA_CODE} = ?", arrayOf(faa), null, null, null,
).use { if (it.moveToFirst()) it.getString(0) else null }

private fun SQLiteDatabase.hasProcedures(faa: String) = query(
    Dtpp.TABLE_NAME, arrayOf(Dtpp.FAA_CODE), "${Dtpp.FAA_CODE} = ?", arrayOf(faa), null, null, null,
).use { it.moveToFirst() }

private fun SQLiteDatabase.homeAirport(code: String, airport: AirportListDataModel, declination: Float): AirportHome {
    if (code.isEmpty()) return AirportHome.Unset
    return query(
        Airports.TABLE_NAME,
        arrayOf(Airports.SITE_NUMBER, Airports.REF_LATTITUDE_DEGREES, Airports.REF_LONGITUDE_DEGREES),
        "${Airports.FAA_CODE} = ? OR ${Airports.ICAO_CODE} = ?", arrayOf(code, code), null, null, null,
    ).use { cursor ->
        if (!cursor.moveToFirst()) return@use AirportHome.Missing(code)
        if (cursor.getString(0) == airport.siteNumber) return@use AirportHome.Here
        val homeLat = cursor.getString(1)?.toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
        val homeLon = cursor.getString(2)?.toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
        if (homeLat == null || homeLon == null || airport.latitude == null || airport.longitude == null) {
            return@use AirportHome.NoPosition(code)
        }
        val origin = Location("").apply {
            latitude = homeLat
            longitude = homeLon
        }
        val result = FloatArray(3)
        Location.distanceBetween(homeLat, homeLon, airport.latitude, airport.longitude, result)
        homeRoute(code, result[0], result[1], result[2], GeoUtils.getMagneticDeclination(origin), declination)
    }
}

private fun Cursor.text(name: String) = getString(getColumnIndexOrThrow(name)).orEmpty().trim()
private fun Cursor.number(name: String) = getInt(getColumnIndexOrThrow(name))

private fun SQLiteDatabase.airportChannels(faa: String): AirportChannels {
    val frequencies = TowerFrequencies(includeAssignments = true)
    query(
        Tower3.TABLE_NAME, arrayOf(Tower3.MASTER_AIRPORT_FREQ_USE, Tower3.MASTER_AIRPORT_FREQ),
        "${Tower3.FACILITY_ID} = ?", arrayOf(faa), null, null, null,
    ).use { cursor ->
        while (cursor.moveToNext()) frequencies.add(cursor.getString(0).orEmpty(), cursor.getString(1).orEmpty())
    }
    return frequencies.channels()
}

private fun SQLiteDatabase.landingAreas(site: String, declination: Float) = query(
    Runways.TABLE_NAME, arrayOf(
        Runways.RUNWAY_ID, Runways.RUNWAY_LENGTH, Runways.RUNWAY_WIDTH, Runways.SURFACE_TYPE,
        Runways.BASE_END_ID, Runways.RECIPROCAL_END_ID, Runways.BASE_END_HEADING, Runways.RECIPROCAL_END_HEADING,
        Runways.BASE_END_RIGHT_TRAFFIC, Runways.RECIPROCAL_END_RIGHT_TRAFFIC,
    ), "${Runways.SITE_NUMBER} = ? AND ${Runways.RUNWAY_LENGTH} > 0", arrayOf(site), null, null,
    "${Runways.RUNWAY_LENGTH} DESC, ${Runways.RUNWAY_ID}",
).use { cursor ->
    buildList {
        while (cursor.moveToNext()) {
            val id = cursor.text(Runways.RUNWAY_ID)
            if (id.isBlank()) continue
            val base = cursor.text(Runways.BASE_END_ID)
            val reciprocal = cursor.text(Runways.RECIPROCAL_END_ID)
            val traffic = buildList {
                if (cursor.text(Runways.BASE_END_RIGHT_TRAFFIC) == "Y" && base.isNotBlank()) add(base)
                if (cursor.text(Runways.RECIPROCAL_END_RIGHT_TRAFFIC) == "Y" && reciprocal.isNotBlank()) add(reciprocal)
            }
            add(LandingArea(
                id, cursor.number(Runways.RUNWAY_LENGTH), cursor.number(Runways.RUNWAY_WIDTH),
                DataUtils.decodeSurfaceType(cursor.text(Runways.SURFACE_TYPE), " · "),
                base, reciprocal, traffic,
                runwayHeading(
                    id, cursor.number(Runways.BASE_END_HEADING), cursor.number(Runways.RECIPROCAL_END_HEADING),
                    declination,
                ),
            ))
        }
    }
}

private fun Cursor.nonBlankLines() = buildList {
    while (moveToNext()) {
        getString(0)?.trim()?.takeIf(String::isNotEmpty)?.let(::add)
    }
}

private fun SQLiteDatabase.airportAttendance(site: String): AirportAttendance {
    val schedules = try {
        query(
            Attendance.TABLE_NAME, arrayOf(Attendance.ATTENDANCE_SCHEDULE),
            "${Attendance.SITE_NUMBER} = ?", arrayOf(site), null, null, Attendance.SEQUENCE_NUMBER,
        ).use(Cursor::nonBlankLines)
    } catch (_: SQLiteException) {
        // Keep the airport and its attendance remarks readable if the schedule table is unavailable.
        null
    }
    val remarks = query(
        Remarks.TABLE_NAME, arrayOf(Remarks.REMARK_TEXT),
        "${Remarks.SITE_NUMBER} = ? AND ${Remarks.REMARK_NAME} LIKE 'A17%'", arrayOf(site), null, null, "_id",
    ).use(Cursor::nonBlankLines)
    return AirportAttendance(schedules, remarks)
}

// These are fixed FAA field codes. Match whole codes so A11 never captures A110 airport remarks.
internal val ownershipRemarkSql = ownershipRemarkCodes.joinToString { "'$it'" }

private fun SQLiteDatabase.ownershipRemarks(site: String) = query(
    Remarks.TABLE_NAME, arrayOf(Remarks.REMARK_NAME, Remarks.REMARK_TEXT),
    "${Remarks.SITE_NUMBER} = ? AND ${Remarks.REMARK_NAME} IN ($ownershipRemarkSql)", arrayOf(site), null, null, "_id",
).use { cursor ->
    buildList {
        while (cursor.moveToNext()) add(cursor.getString(0) to cursor.getString(1).orEmpty())
    }
}

private fun SQLiteDatabase.airportRemarks(site: String, faa: String) = buildList {
    addAll(query(
        Remarks.TABLE_NAME, arrayOf(Remarks.REMARK_TEXT),
        "${Remarks.SITE_NUMBER} = ? AND ${Remarks.REMARK_NAME} IN ('E147', 'A3', 'A24', 'A70', 'A75', 'A82')",
        arrayOf(site), null, null, null,
    ).use(Cursor::nonBlankLines))

    // Keep non-towered remarks when no satellite frequencies are listed.
    val nonTowered = query(
        Tower1.TABLE_NAME, arrayOf(Tower1.FACILITY_TYPE), "${Tower1.SITE_NUMBER} = ?",
        arrayOf(site), null, null, null,
    ).use { it.moveToFirst() && it.getString(0) == "NON-ATCT" }
    if (nonTowered && query(
            Tower7.TABLE_NAME, arrayOf(Tower7.SATELLITE_AIRPORT_SITE_NUMBER),
            "${Tower7.SATELLITE_AIRPORT_SITE_NUMBER} = ?", arrayOf(site), null, null, null,
        ).use { !it.moveToFirst() }
    ) {
        addAll(query(
            Tower6.TABLE_NAME, arrayOf(Tower6.REMARK_TEXT),
            "${Tower6.FACILITY_ID} = ?", arrayOf(faa), null, null, Tower6.ELEMENT_NUMBER,
        ).use(Cursor::nonBlankLines))
    }
}
