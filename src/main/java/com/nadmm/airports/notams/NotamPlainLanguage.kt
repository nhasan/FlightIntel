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

/**
 * NOTAM text with its contractions written out, as the FAA's NOTAM
 * contractions have them: TWY D HLDG PSN SIGN LGT U/S reads TAXIWAY D
 * HOLDING POSITION SIGN LIGHT UNSERVICEABLE. Only words of their own are
 * written out, so idents, coordinates and heights such as 183FT are kept as
 * they are, and so is the case, as a word that isn't known may be an ident.
 * So are the parts of an obstruction study's number, such as the AGL, the
 * FAA's Great Lakes region, in ASN 2024-AGL-12377-NRA, or the PERM in
 * 2024-ASO-14465 THRU 14468-OE-PERM, while other words joined by hyphens,
 * such as SFC-400FT, MON-FRI or TWY-CL-LGT, are written out.
 * Terms pilots know as they are, such as ILS, DA or PAPI, are kept too.
 */
object NotamPlainLanguage {
    private val word = "(?<![A-Z0-9/])[A-Z]+(?:/[A-Z]+)?(?![A-Z0-9/])".toPattern()
    // An obstruction study's number: its year, the FAA region and a number,
    // then its kind, 2024-AGL-12377-NRA; and the end of a range, 14468-OE-PERM
    private val identifier = Regex(
        """\b\d{4}-[A-Z]{3}-\d+(?:-[A-Z0-9]+)*|\b\d+-(?:OE|NRA)\b(?:-[A-Z]+)*""" +
            // CD and CK can also be taxiway identifiers. Expand TWY itself.
            """|(?<=\b(?:TWY|TAXIWAY)S?)[\s-]+(?:CD|CK)\b""",
    )

    private val contractions = mapOf(
        "ABN" to "AERODROME BEACON",
        "ABV" to "ABOVE",
        "ACFT" to "AIRCRAFT",
        "ACT" to "ACTIVE",
        "AD" to "AERODROME",
        "ADJ" to "ADJACENT",
        "AGL" to "ABOVE GROUND LEVEL",
        "ALS" to "APPROACH LIGHT SYSTEM",
        "ALT" to "ALTITUDE",
        "ALTN" to "ALTERNATE",
        "AMDT" to "AMENDMENT",
        "APCH" to "APPROACH",
        "APPROX" to "APPROXIMATELY",
        "ARPT" to "AIRPORT",
        "ARR" to "ARRIVAL",
        "ASPH" to "ASPHALT",
        "AUTH" to "AUTHORIZED",
        "AVBL" to "AVAILABLE",
        "BCN" to "BEACON",
        "BCST" to "BROADCAST",
        "BLW" to "BELOW",
        "BRKG" to "BRAKING",
        "BTN" to "BETWEEN",
        "CD" to "CLEARANCE DELIVERY",
        "CK" to "CHECK",
        "CL" to "CENTERLINE",
        "CLSD" to "CLOSED",
        "COM" to "COMMUNICATIONS",
        "CONC" to "CONCRETE",
        "COND" to "CONDITION",
        "CONT" to "CONTINUOUS",
        "CRS" to "COURSE",
        "CTC" to "CONTACT",
        "CTL" to "CONTROL",
        "DCMSND" to "DECOMMISSIONED",
        "DCT" to "DIRECT",
        "DEP" to "DEPARTURE",
        "DER" to "DEPARTURE END OF RUNWAY",
        "DLY" to "DAILY",
        "DSPLCD" to "DISPLACED",
        "EB" to "EASTBOUND",
        "EFF" to "EFFECTIVE",
        "ELEV" to "ELEVATION",
        "EMERG" to "EMERGENCY",
        "EQUIP" to "EQUIPMENT",
        "EST" to "ESTIMATED",
        "EXC" to "EXCEPT",
        "FAC" to "FACILITY",
        "FICON" to "FIELD CONDITION",
        "FLG" to "FLASHING",
        "FLT" to "FLIGHT",
        "FLTCK" to "FLIGHT CHECK",
        "FREQ" to "FREQUENCY",
        "FRI" to "FRIDAY",
        "FT" to "FEET",
        "GND" to "GROUND",
        "GP" to "GLIDE PATH",
        "HAZ" to "HAZARD",
        "HEL" to "HELICOPTER",
        "HLDG" to "HOLDING",
        "HR" to "HOUR",
        "HRS" to "HOURS",
        "IAP" to "INSTRUMENT APPROACH PROCEDURE",
        "INBD" to "INBOUND",
        "INOP" to "INOPERATIVE",
        "INST" to "INSTRUMENT",
        "INT" to "INTERSECTION",
        "INTL" to "INTERNATIONAL",
        "LGT" to "LIGHT",
        "LGTD" to "LIGHTED",
        "LGTS" to "LIGHTS",
        "LIRL" to "LOW INTENSITY RUNWAY LIGHTS",
        "MAINT" to "MAINTENANCE",
        "MIRL" to "MEDIUM INTENSITY RUNWAY LIGHTS",
        // As in MNT CTAF; NOT MNT reads as one, UNMONITORED
        "MNT" to "MONITOR",
        "MON" to "MONDAY",
        "MSL" to "MEAN SEA LEVEL",
        "NA" to "NOT AUTHORIZED",
        "NAV" to "NAVIGATION",
        "NB" to "NORTHBOUND",
        "NE" to "NORTHEAST",
        "NM" to "NAUTICAL MILES",
        "NTL" to "NATIONAL",
        "NW" to "NORTHWEST",
        "OBS" to "OBSERVED",
        "OBSC" to "OBSCURED",
        "OBST" to "OBSTACLE",
        "OPR" to "OPERATORS",
        "OPS" to "OPERATIONS",
        "OTS" to "OUT OF SERVICE",
        "OUBD" to "OUTBOUND",
        "PAEW" to "PERSONNEL AND EQUIPMENT WORKING",
        "PCL" to "PILOT CONTROLLED LIGHTING",
        "PCT" to "PERCENT",
        "PERM" to "PERMANENT",
        "PJE" to "PARACHUTE JUMPING EXERCISE",
        "PN" to "PRIOR NOTICE REQUIRED",
        "PPR" to "PRIOR PERMISSION REQUIRED",
        "PROC" to "PROCEDURE",
        "PSN" to "POSITION",
        "RCLL" to "RUNWAY CENTERLINE LIGHTS",
        "REIL" to "RUNWAY END IDENTIFIER LIGHTS",
        "RMNDR" to "REMAINDER",
        "RQMNTS" to "REQUIREMENTS",
        "RTS" to "RETURN TO SERVICE",
        "RWY" to "RUNWAY",
        "SAT" to "SATURDAY",
        "SB" to "SOUTHBOUND",
        "SE" to "SOUTHEAST",
        "SFC" to "SURFACE",
        "SKED" to "SCHEDULED",
        "SN" to "SNOW",
        "SR" to "SUNRISE",
        "SS" to "SUNSET",
        "STD" to "STANDARD",
        "SUN" to "SUNDAY",
        "SVC" to "SERVICE",
        "SW" to "SOUTHWEST",
        "TAX" to "TAXIING",
        "TDZ" to "TOUCHDOWN ZONE",
        "TDZL" to "TOUCHDOWN ZONE LIGHTS",
        "TEL" to "TELEPHONE",
        "TFC" to "TRAFFIC",
        "THR" to "THRESHOLD",
        "THRU" to "THROUGH",
        "THU" to "THURSDAY",
        "TIL" to "UNTIL",
        "TKOF" to "TAKEOFF",
        "TUE" to "TUESDAY",
        "TWR" to "TOWER",
        "TWY" to "TAXIWAY",
        "TXL" to "TAXILANE",
        "U/S" to "UNSERVICEABLE",
        "UAS" to "UNMANNED AIRCRAFT SYSTEM",
        "UNREL" to "UNRELIABLE",
        "UNUSBL" to "UNUSABLE",
        "VIS" to "VISIBILITY",
        "WB" to "WESTBOUND",
        "WED" to "WEDNESDAY",
        "WEF" to "WITH EFFECT FROM",
        "WI" to "WITHIN",
        "WID" to "WIDE",
        "WIP" to "WORK IN PROGRESS",
        "WX" to "WEATHER",
        "XNG" to "CROSSING",
    )

    /** Contractions that read differently together than apart */
    private val PHRASES = mapOf(
        Regex("""(?<![A-Z0-9/])CDN\s+FAC(?![A-Z0-9/])""") to "COORDINATION FACILITY",
        Regex("(?<![A-Z0-9/])NOT MNT(?![A-Z0-9/])") to "UNMONITORED",
    )

    fun decode(text: String, preserve: Regex? = null, additional: Map<String, String> = emptyMap()): String {
        // Phrases first: NOT MNT is unmonitored (FAA Order JO 7930.2, as COND NOT MNT), MNT alone monitor
        val phrased = PHRASES.entries.fold(text) { s, [phrase, meaning] -> phrase.replace(s, meaning) }
        val identifiers = identifier.findAll(phrased).map { it.range }.toMutableList()
        preserve?.findAll(phrased)?.mapTo(identifiers) { it.range }
        // Reuse one matcher for the whole notice. Most words need no substitution.
        val words = word.matcher(phrased)
        return buildString(phrased.length) {
            var offset = 0
            while (words.find()) {
                val token = words.group()
                val meaning = additional[token] ?: contractions[token] ?: continue
                val start = words.start()
                if (identifiers.any { start in it }) continue
                append(phrased, offset, start)
                append(meaning)
                offset = words.end()
            }
            append(phrased, offset, phrased.length)
        }
    }
}
