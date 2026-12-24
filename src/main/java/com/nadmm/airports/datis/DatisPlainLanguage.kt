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

package com.nadmm.airports.datis

import com.nadmm.airports.notams.NotamPlainLanguage
import com.nadmm.airports.utils.DataUtils

/** D-ATIS combines a weather observation with runway assignments and local instructions. */
internal object DatisPlainLanguage {
    // FAA JO 7340.2, plus the inflections and spellings used in airport broadcasts.
    private val contractions = mapOf(
        "ADV" to "ADVISE",
        "ADVS" to "ADVISE",
        "ADZ" to "ADVISE",
        "ADZY" to "ADVISORY",
        "ADZYS" to "ADVISORIES",
        "APCHS" to "APPROACHES",
        "ARRG" to "ARRIVING",
        "ARRS" to "ARRIVALS",
        "BA" to "BRAKING ACTION",
        "CIG" to "CEILING",
        "CLNC" to "CLEARANCE",
        "CLNCS" to "CLEARANCES",
        "DEPG" to "DEPARTING",
        "DEPS" to "DEPARTURES",
        "DEPTG" to "DEPARTING",
        "DLVRY" to "DELIVERY",
        "DPCR" to "DEPARTURE PROCEDURE",
        "EFCT" to "EFFECT",
        "EXP" to "EXPECT",
        "EXPC" to "EXPECT",
        "EXPT" to "EXPECT",
        "INFO" to "INFORMATION",
        "LAHSO" to "LAND AND HOLD SHORT OPERATIONS",
        "LDG" to "LANDING",
        "LNDG" to "LANDING",
        "PARL" to "PARALLEL",
        "RAIL" to "RUNWAY ALIGNMENT INDICATOR LIGHTS",
        "REQ" to "REQUEST",
        "RMK" to "REMARKS",
        "RWYS" to "RUNWAYS",
        "SIMUL" to "SIMULTANEOUS",
        "TRSN" to "TRANSITION",
        "TWYS" to "TAXIWAYS",
        "VCNTY" to "VICINITY",
        "VCY" to "VICINITY",
        "VSBY" to "VISIBILITY",
        "XPECT" to "EXPECT",
    )

    // SAT in "SAT ARR INFO" is San Antonio. TWY SS is not a reference to sunset.
    private val identifiers = Regex(
        """(?m)^[ \t]*[A-Z0-9]{3,4}(?=\s+(?:(?:ARR|DEP|ARRIVAL|DEPARTURE)\s+)?(?:(?:D-)?ATIS|INFO(?:RMATION)?)\b)""" +
            """|(?<=\b(?:TWY|TAXIWAY)S?)\s+[A-Z]{2}\b""" +
            """|\b[A-Z]{3}(?=\s+(?:VOR|VORTAC|NDB)\b)""",
        RegexOption.IGNORE_CASE,
    )
    private val word = Regex("""(?<![\w/])[A-Za-z]+(?![\w/])""")
    private val time = Regex("""\b(INFO(?:RMATION)?\s+[A-Z]\s+)([01]\d|2[0-3])([0-5]\d)Z\b""", RegexOption.IGNORE_CASE)
    private val information = Regex("""\bINFORMATION(\s+)([A-Z])(?![\w/-])""", RegexOption.IGNORE_CASE)
    private val peakWind = Regex("""(?<![\w/])PK\s+WND(?![\w/])""", RegexOption.IGNORE_CASE)
    private val joinedRunway = Regex("""\bRWY(?=(?:0?[1-9]|[12]\d|3[0-6])[LRC]?\b)""")
    private val visual = Regex("""\bVIS(?=\s+(?:APCHS?|APPROACH(?:ES)?|RWYS?|RUNWAYS?|[0-3]?\d[LRC])\b)""")
    private val visualRunways = Regex("""\bAPCHS? IN USE VIS \d{1,2}[LRC]?(?:, VIS \d{1,2}[LRC]?)*\b""")
    private val glideSlope = Regex("""\bGS(?=\s+(?:OTS|U/S|INOP|UNREL)\b)""")
    private val innerMarker = Regex("""\bIM(?=\s+RWY\b)""")
    private val vicinity = Regex("""\bVC(?=\s+OF\b)""")
    private val airport = Regex("""(?<=\bOF\s)AP\b""")
    private val hazardous = Regex("""\bHAZUS(?=\s+(?:WX|WEATHER)\b)""")
    private val from = Regex("""\bFM(?=\s+(?:FLT SVC|FLIGHT SERVICE|FSS)\b)""")
    private val departureProcedure = Regex("""\bDP(?=\s+AND\s+(?:TRSN|TRANSITION)\b)""")
    private val sentenceBreak = Regex("""(?<=\.)[ \t]+(?=[A-Z0-9]|\.\.\.)""")

    // Only normalize known contractions in mixed-case broadcasts. Leave identifiers as published.
    private fun normalizeContractions(text: String): String {
        if (text.none(Char::isLowerCase)) return text
        val preserved = identifiers.findAll(text).map { it.range }.toList()
        return word.replace(text) { match ->
            val code = match.value.uppercase()
            if (code in contractions && preserved.none { match.range.first in it }) code else match.value
        }
    }

    fun decode(text: String): String {
        val timed = time.replace(normalizeContractions(text)) { match ->
            val [info, hour, minute] = match.destructured
            "$info$hour:$minute UTC"
        }
        val instructions = timed
            .replace(peakWind, "PEAK WIND")
            .replace(joinedRunway, "RWY ")
            .replace(visualRunways) { it.value.replace("VIS ", "VISUAL ") }
            .replace(visual, "VISUAL")
            .replace(glideSlope, "GLIDE SLOPE")
            .replace(innerMarker, "INNER MARKER")
            .replace(vicinity, "VICINITY")
            .replace(airport, "AIRPORT")
            .replace(hazardous, "HAZARDOUS")
            .replace(from, "FROM")
            .replace(departureProcedure, "DEPARTURE PROCEDURE")
        val decoded = NotamPlainLanguage.decode(DatisWeather.decode(instructions), identifiers, contractions)
        // Expand the letter after INFO has been written out and the issue time has been decoded.
        val phonetic = information.replace(decoded) { match ->
            val [space, letter] = match.destructured
            "INFORMATION$space${DataUtils.getPhoneticAlphabet(letter.uppercase()).uppercase()}"
        }
        // Radio broadcasts often arrive as one paragraph. Keep decimal points and existing line breaks intact.
        return sentenceBreak.replace(phonetic, "\n")
    }
}
