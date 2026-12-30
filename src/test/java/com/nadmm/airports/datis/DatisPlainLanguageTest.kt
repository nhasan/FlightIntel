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
import org.junit.Assert.assertEquals
import org.junit.Test

class DatisPlainLanguageTest {
    private fun checkReport(expected: String, raw: String) {
        assertEquals(expected, DatisPlainLanguage.decode(raw))
    }

    @Test fun combinedReportKeepsOperationalDetailsAndExpandsWeather() {
        checkReport(
            "SJC ATIS INFORMATION ALPHA 01:53 UTC.\nWIND CALM, VISIBILITY 10 STATUTE MILES, " +
                "SCATTERED CLOUDS AT 7,000 FEET, BROKEN CLOUDS AT 10,000 FEET, TEMPERATURE 11°C, " +
                "DEW POINT 0°C, ALTIMETER 30.30 inHg (THREE ZERO THREE ZERO).\n" +
                "RNAV Y, RNAV Z, FAIRGROUNDS VISUAL, RUNWAY 30L APPROACHES IN USE.\n" +
                "DEPARTING RUNWAYS 30L AND 30R.\nTAXIWAY V CLOSED BETWEEN V3 AND D.\n" +
                "GLIDE SLOPE OUT OF SERVICE, RUNWAY 12R RUNWAY ALIGNMENT INDICATOR LIGHTS OUT OF SERVICE.\n" +
                "BIRD ACTIVITY VICINITY AIRPORT.\nCONTACT 121.7 FOR CLEARANCE DELIVERY.\n...ADVISE YOU HAVE INFORMATION ALPHA.",
            "SJC ATIS INFO A 0153Z. 00000KT 10SM SCT070 BKN100 11/00 A3030 (THREE ZERO THREE ZERO). " +
                "RNAV Y, RNAV Z, FAIRGROUNDS VISUAL, RWY 30L APCHS IN USE. DEPG RWYS 30L AND 30R. " +
                "TWY V CLSD BTN V3 AND D. GS OTS, RWY 12R RAIL OTS. " +
                "BIRD ACTIVITY VCNTY ARPT. CTC 121.7 FOR CLNC DLVRY. ...ADVS YOU HAVE INFO A.",
        )
    }

    @Test fun distinguishesVisualApproachesFromVisibility() {
        checkReport(
            "ATL ARRIVAL INFORMATION ECHO 00:52 UTC.\nSIMULTANEOUS APPROACHES IN USE VISUAL 26R, " +
                "VISUAL 27L, VISUAL 28.\nINNER MARKER RUNWAY 28 OUT OF SERVICE.\n" +
                "VISIBILITY 2.\nVISUAL APPROACH RUNWAY 10.",
            "ATL ARR INFO E 0052Z. SIMUL APCHS IN USE VIS 26R, VIS 27L, VIS 28. " +
                "IM RWY 28 OTS. VIS 2. VIS APCH RWY 10.",
        )
    }

    @Test fun separateDeparturePreservesProcedureAndTaxiwayIds() {
        checkReport(
            "ATL DEPARTURE INFORMATION ROMEO 00:52 UTC.\nSIMULTANEOUS DEPARTURES, DEPARTING RUNWAYS 26L, 27R.\n" +
                "EXPECT RNAV OFF THE GROUND DEPARTING RUNWAY 26L.\nTAXIWAY R10 CLOSED.\n" +
                "LAND AND HOLD SHORT OPERATIONS IN EFFECT.\nBIRD ACTIVITY VICINITY OF AIRPORT.",
            "ATL DEP INFO R 0052Z.\nSIMUL DEPS, DEPG RWYS 26L, 27R. " +
                "XPECT RNAV OFF THE GROUND DEPTG RWY 26L. TWY R10 CLSD. LAHSO IN EFCT. BIRD ACTIVITY VC OF AP.",
        )
    }

    @Test fun peakWindCeilingAndBrakingAdvisoriesKeepThePublishedReadings() {
        checkReport(
            "REMARKS AO2 PEAK WIND 25026/1620 CEILING 004V010.\nBRAKING ACTION ADVISORIES IN EFFECT.\n" +
                "BRAKING ACTION GOOD RUNWAY 04L.",
            "RMK AO2 PK  WND 25026/1620 CIG 004V010. BA ADZYS IN EFCT. BA GOOD RWY 04L.",
        )
        checkReport("PEAK WIND, CEILING, BRAKING ACTION, ADVISORIES.", "pk wnd, cig, ba, adzys.")
        checkReport("ADVISE BRAKING ACTION.\nADVISORY.", "ADZ BA. ADZY.")
    }

    @Test fun informationLettersArePhoneticOnlyWhenStandalone() {
        checkReport(
            "SAT ARRIVAL INFORMATION BRAVO 12:34 UTC.\nTAXIWAY B CLOSED.\nADVISE YOU HAVE INFORMATION\nBRAVO.",
            "SAT ARR INFORMATION B 1234Z. TWY B CLSD. ADZ YOU HAVE INFO\nB.",
        )
        checkReport("INFORMATION KILO.", "information k.")
        checkReport(
            "INFORMATION ALPHA, INFORMATION FOR CO, INFORMATION R10, INFORMATION A/B, INFORMATION A-1.",
            "INFORMATION ALPHA, INFO FOR CO, INFO R10, INFORMATION A/B, INFORMATION A-1.",
        )
    }

    @Test fun identifiersAndPartialCodesStayIntact() {
        checkReport(
            "TAXIWAY BA CLOSED.\nTAXIWAY BA, CIG VOR, PK WND2, PK, WND, BA2, CIGS, ADZYS1.",
            "TWY BA CLSD. TAXIWAY BA, CIG VOR, PK WND2, PK, WND, BA2, CIGS, ADZYS1.",
        )
        checkReport("TAXIWAY  BA, TAXIWAYS\nBA, Taxiway Ba, Cig VOR.", "TWY  BA, TWYS\nBA, Taxiway Ba, Cig VOR.")
    }

    @Test fun gustsVariableDirectionMixedMilesAndBelowFreezing() {
        checkReport(
            "WIND FROM 080° AT 12 KNOTS GUSTING TO 24 KNOTS, VARYING FROM 050° TO 120°, " +
                "VISIBILITY 1 1/2 STATUTE MILES, LIGHT SNOW, MIST, OVERCAST CLOUDS AT 800 FEET, " +
                "TEMPERATURE -2°C, DEW POINT -11°C, ALTIMETER 29.92 inHg.\nREMARKS AO2 SLP123.",
            "08012G24KT 050V120 1 1/2SM -SN BR OVC008 M02/M11 A2992. RMK AO2 SLP123.",
        )
    }

    @Test fun denverInstructionsUseLocalContextForAmbiguousWords() {
        checkReport(
            "HAZARDOUS WEATHER INFORMATION FOR CO AVAILABLE FROM FLIGHT SERVICE.\n" +
                "DEPARTING RUNWAY 25, RUNWAY 3 4 LEFT.\nEXPECT ILS.\n" +
                "ADVISE RAMP TOWER OF DEPARTURE PROCEDURE AND TRANSITION.\nDP 5 FM RPT RWY99.",
            "HAZUS WX INFO FOR CO AVBL FM FLT SVC. DEPG RWY25, RWY 3 4 LEFT. EXPC ILS. " +
                "ADZ RAMP TWR OF DP AND TRSN. DP 5 FM RPT RWY99.",
        )
    }

    @Test fun weatherLimitsAndAmbiguousSymbolsAreLocalToObservation() {
        checkReport(
            "WIND VARIABLE AT 1 KNOT, VISIBILITY LESS THAN 1/4 STATUTE MILE, " +
                "RUNWAY 04L VISUAL RANGE 1,000 FEET TO MORE THAN 6,000 FEET, SMALL HAIL, " +
                "VERTICAL VISIBILITY 100 FEET, TEMPERATURE -0°C, DEW POINT -1°C, ALTIMETER 29.98 inHg.\n" +
                "GS 150.\nGLIDE SLOPE UNSERVICEABLE.\nBR UP.",
            "VRB01KT M1/4SM R04L/1000VP6000FT GS VV001 M00/M01 A2998. GS 150. GS U/S. BR UP.",
        )
    }

    @Test fun sharedWeatherDescriptionsAndCloudTypes() {
        checkReport(
            "WIND FROM 360° AT 9 KNOTS, VISIBILITY 1 STATUTE MILE, LIGHT RAIN, " +
                "FEW CLOUDS AT 1,500 FEET (TOWERING CUMULUS), BROKEN CLOUDS AT 3,000 FEET (CUMULONIMBUS).",
            "36009KT 1SM -RA FEW015TCU BKN030CB.",
        )
        checkReport("VISIBILITY MORE THAN 6 STATUTE MILES, SKY CLEAR.", "P6SM SKC.")
        checkReport("VISIBILITY 10 STATUTE MILES, CLEAR BELOW 12,000 FEET ABOVE GROUND LEVEL.", "10SM CLR.")
    }

    @Test fun identifiersTimesAndRunwayPairsSurviveWithoutWeatherContext() {
        checkReport(
            "SAT ARRIVAL ATIS INFORMATION ZULU 23:59 UTC.\n  RUNWAY 04/22 CLOSED.\n" +
                "TAXIWAY SS AND TAXIWAY NE.\nSAT VOR.\n11/02 22/19 A3030.\n5/5/5.\n" +
                "R22/1200FT.\nCONTACT GROUND 121.75.\nILS RUNWAY 31L.\n2026-AGL-12377-NRA.",
            "SAT ARR ATIS INFO Z 2359Z.\n  RWY 04/22 CLSD. " +
                "TWY SS AND TWY NE. SAT VOR. 11/02 22/19 A3030. 5/5/5. " +
                "R22/1200FT. CTC GND 121.75. ILS RWY31L. 2026-AGL-12377-NRA.",
        )
    }

    @Test fun directRoutesKeepStationAndNavaidIdentifiers() {
        checkReport(
            "NTL ATIS INFORMATION BRAVO.\nEXPECT DIRECT OPR VOR.",
            "NTL ATIS INFO B. EXPECT DCT OPR VOR.",
        )
        checkReport(
            "CHECK WITH CLEARANCE DELIVERY ON 121.7.\nTAXIWAY CD CLOSED.",
            "CK WITH CD ON 121.7. TWY CD CLSD.",
        )
    }

    @Test fun malformedOrUnrecognizedCodesRemainReadableInPlace() {
        checkReport(
            "SUN ATIS INFORMATION MIKE 2561Z.\n99922KT 1/0SM OVC/// 01/ A29XX.\n" +
                "VISIBILITY 10 STATUTE MILES, LIGHT RAIN XYZRA BKN120X.\n04/22 A1234.\nNOTX RWYS3",
            "SUN ATIS INFO M 2561Z. 99922KT 1/0SM OVC/// 01/ A29XX. " +
                "10SM -RA XYZRA BKN120X. 04/22 A1234. NOTX RWYS3",
        )
    }

    @Test fun datisExtensionsDoNotChangeNotamMeanings() {
        assertEquals("SATURDAY VISIBILITY 26R INFORMATION", NotamPlainLanguage.decode("SAT VIS 26R INFORMATION"))
        assertEquals("SIMUL DEPG RUNWAY 12", NotamPlainLanguage.decode("SIMUL DEPG RWY 12"))
        val raw = "PK WND CIG BA ADZYS INFORMATION A"
        assertEquals(raw, NotamPlainLanguage.decode(raw))
    }
}
