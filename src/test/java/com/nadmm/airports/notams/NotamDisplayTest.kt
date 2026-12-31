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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class NotamDisplayTest {
    private val now = Instant.parse("2026-12-12T04:30:00Z")

    /** As FlightIntel-api sends them, cut down */
    private val json = """
        [
          {"classification": "FDC", "notamID": "6/6816", "xovernotamID": null, "location": "TTN",
           "text": "IAP TRENTON MERCER, TRENTON, NJ.\nRNAV (GPS) RWY 34, ORIG-E...",
           "effectiveStart": "2026-08-20T15:40:00.000Z", "effectiveEnd": "2028-08-20T15:40:00.000Z",
           "estimatedEnd": "Y", "issued": "2026-08-20T15:40:00.000Z"},
          {"classification": "DOM", "notamID": "12/025", "xovernotamID": "A1234/26", "location": "TTN",
           "text": "RWY 06/24 CLSD EXC XNG", "effectiveStart": "2026-12-09T12:00:00.000Z",
           "effectiveEnd": "2026-12-12T05:10:00.000Z", "estimatedEnd": "N", "issued": "2026-12-09T11:00:00.000Z"},
          {"classification": "DOM", "notamID": "12/031", "xovernotamID": null, "location": "TTN",
           "text": "AIRSPACE FLTCK ACFT OPS", "effectiveStart": "2026-12-12T07:30:00.000Z",
           "effectiveEnd": null, "estimatedEnd": "N", "issued": "2026-12-10T17:49:00.000Z"},
          {"classification": "DOM", "notamID": "11/014", "xovernotamID": null, "location": "N87",
           "text": "OBST TOWER LGT (ASR 1049863) U/S", "effectiveStart": "2026-11-07T00:00:00.000Z",
           "effectiveEnd": "2027-01-07T00:00:00.000Z", "estimatedEnd": "N", "issued": "2026-11-07T00:00:00.000Z"}
        ]
    """.trimIndent()

    private val items = NotamParser.parse(json.byteInputStream()).map { NotamItem.from(it, "TTN") }

    @Test
    fun readsWhatTheApiSends() {
        val fdc = items[0]
        assertEquals("FDC 6/6816", fdc.number)
        assertEquals("FDC:6/6816", fdc.key)
        assertEquals(NotamSubject.PROCEDURES, fdc.subject)
        assertEquals(true, fdc.estimatedEnd)
        assertEquals(Instant.parse("2026-08-20T15:40:00Z"), fdc.start)
        assertEquals("A1234/26", items[1].icaoNumber)
        assertNull(items[2].end)
        // At another location, which it names
        assertEquals("N87", items[3].otherLocation)
        assertNull(items[0].otherLocation)
    }

    @Test
    fun subjectsComeFromTheKeyword() {
        assertEquals(
            listOf(NotamSubject.PROCEDURES, NotamSubject.RUNWAYS, NotamSubject.AIRSPACE, NotamSubject.OBSTACLES),
            items.map { it.subject },
        )
        assertEquals(NotamSubject.TAXIWAYS, NotamSubject.of("APRON"))
        assertEquals(NotamSubject.OTHER, NotamSubject.of("A0332/26"))
    }

    @Test
    fun closuresAndOutages() {
        assertEquals(NotamRestriction.CLOSED, items[1].restriction)
        assertEquals(NotamRestriction.OUT_OF_SERVICE, items[3].restriction)
        assertNull(items[2].restriction)
        // Only as words of their own
        val notam = Notam().apply { notamID = "1/1"; text = "NAV VOR/DME RWY 06 OTS/TEST" }
        assertNull(NotamItem.from(notam, "TTN").restriction)
    }

    @Test
    fun cardExpiration() {
        val item = items[1].copy(end = now.plusSeconds(8100))
        fun countdown(at: Instant) = NotamDisplay.expirationLabel(item, at)
        assertEquals("Ends in 2 h 15 min", countdown(now))
        assertNull(countdown(now.plusSeconds(8100)))
        assertEquals("Ends in 1 h", countdown(now.plusSeconds(4500)))
        assertEquals("Ends in 15 min", countdown(now.plusSeconds(7200)))
        assertEquals("Ends in <1 min", countdown(now.plusSeconds(8099)))
        assertNull(NotamDisplay.expirationLabel(items[2], now))
        val estimated = item.copy(end = now.plusSeconds(90000), estimatedEnd = true)
        assertEquals("Est. end in 1 d 1 h", NotamDisplay.expirationLabel(estimated, now))
        val night = scheduled("DLY 0000-0600")
        assertNull(NotamDisplay.expirationLabel(night, now))
        val cutoff = requireNotNull(night.end).minus(Duration.ofDays(10))
        assertNull(NotamDisplay.expirationLabel(night, cutoff))
        assertEquals("Ends in 9 d", NotamDisplay.expirationLabel(night, cutoff.plusNanos(1)))
    }

    @Test
    fun distantStartsAndWindowsKeepStatusAndPublishedTimesWithoutCountdowns() {
        val start = now.plus(Duration.ofDays(10))
        val upcoming = items[2].copy(start = start)
        assertEquals("Upcoming", NotamDisplay.status(upcoming, now))
        assertEquals("22 Dec 04:30Z – permanent", NotamDisplay.period(upcoming, null, now))
        assertEquals("Starts in 9 d", NotamDisplay.status(upcoming, now.plusSeconds(1)))
        assertEquals("Starts in 2 d 23 h", NotamDisplay.status(upcoming, now.plusSeconds(7 * 86400 + 1)))

        val window = scheduled("2612220430 TO 2701010430")
        assertEquals("Upcoming", NotamDisplay.status(window, now))
        assertEquals("Next in 9 d", NotamDisplay.status(window, now.plusSeconds(1)))
        assertEquals("Active", NotamDisplay.status(window, start))
        assertEquals("Active until 31 Dec 23:30 EST",
            NotamDisplay.keyStatus(window, ZoneId.of("America/New_York"), start))
        assertEquals("Active for 9 d", NotamDisplay.status(window, start.plusSeconds(1)))
        assertNull(NotamDisplay.expirationLabel(window, start))
    }

    @Test
    fun statuses() {
        assertEquals("In effect", NotamDisplay.status(items[0], now))
        assertEquals("In effect", NotamDisplay.status(items[1], now))
        assertEquals("Starts in 3 h", NotamDisplay.status(items[2], now))
        assertEquals(NotamTiming.UPCOMING, NotamDisplay.timing(items[2], now))
        val permanent = items[2].copy(start = Instant.parse("2026-12-01T00:00:00Z"))
        assertEquals("Permanent", NotamDisplay.status(permanent, now))
        assertEquals("1 min", NotamDisplay.duration(Duration.ofSeconds(20)))
        // Hours under a day, then days
        assertEquals("23 h", NotamDisplay.duration(Duration.ofMinutes(23 * 60 + 59)))
        assertEquals("1 d", NotamDisplay.duration(Duration.ofHours(24)))
        assertEquals("1 d", NotamDisplay.duration(Duration.ofMinutes(47 * 60 + 59)))
        assertEquals("2 d", NotamDisplay.duration(Duration.ofHours(48)))
    }

    @Test
    fun inEffectFirstClosuresFirstThenNewest() {
        val start = Instant.parse("2026-12-01T00:00:00Z")
        val base = items[1].copy(restriction = null)
        val older = base.copy(key = "older", start = start)
        val newer = base.copy(key = "newer", start = start.plusSeconds(3600))
        val closed = base.copy(key = "closed", start = start.minusSeconds(3600), restriction = NotamRestriction.CLOSED)
        val later = base.copy(key = "later", start = now.plusSeconds(7200))
        val soon = base.copy(key = "soon", start = now.plusSeconds(600))
        val arranged = NotamDisplay.arrange(listOf(later, older, soon, newer, closed), now)
        assertEquals(listOf("closed", "newer", "older", "soon", "later"), arranged.getValue(NotamSubject.RUNWAYS).map { it.key })
        // Subjects in their own order
        assertEquals(
            listOf(NotamSubject.RUNWAYS, NotamSubject.PROCEDURES, NotamSubject.AIRSPACE, NotamSubject.OBSTACLES),
            NotamDisplay.arrange(items, now).keys.toList(),
        )
    }

    @Test
    fun timesInUtc() {
        assertEquals("9 Dec 12:00Z – 12 Dec 05:10Z", NotamDisplay.period(items[1], null, now))
        assertEquals("20 Aug 15:40Z – 20 Aug 2028 15:40Z est.", NotamDisplay.period(items[0], null, now))
        assertEquals("12 Dec 07:30Z – permanent", NotamDisplay.period(items[2], null, now))
        assertEquals("10 Dec 17:49Z", NotamDisplay.time(items[2].issued!!, null, now))
    }

    @Test
    fun timesInAZone() {
        val eastern = ZoneId.of("America/New_York")
        assertEquals("9 Dec 07:00 EST – 12 Dec 00:10 EST", NotamDisplay.period(items[1], eastern, now))
        // An estimated end is marked here too
        assertEquals("20 Aug 11:40 EDT – 20 Aug 2028 11:40 EDT est.", NotamDisplay.period(items[0], eastern, now))
        // Each time with its own zone, across the start of daylight saving
        val acrossDst = items[1].copy(end = Instant.parse("2027-03-23T14:01:00Z"))
        assertEquals("9 Dec 07:00 EST – 23 Mar 2027 10:01 EDT", NotamDisplay.period(acrossDst, eastern, now))
        assertEquals("10 Dec 12:49 EST", NotamDisplay.time(items[2].issued!!, eastern, now))
    }

    @Test
    fun asText() {
        assertEquals(
            "TTN 12/025 (A1234/26) - RWY 06/24 CLSD EXC XNG\n9 Dec 12:00Z – 12 Dec 05:10Z",
            NotamDisplay.asText(items[1], "TTN", null, now),
        )
        // In the times shown
        assertEquals(
            "9 Dec 07:00 EST – 12 Dec 00:10 EST",
            NotamDisplay.asText(items[1], "TTN", ZoneId.of("America/New_York"), now).substringAfter("\n"),
        )
        assertEquals("N87 11/014", NotamDisplay.asText(items[3], "TTN", null, now).substringBefore(" - "))
    }

    @Test
    fun reportActionsPreserveLineBreaksInTheNotice() {
        val text = "RWY 06/24 CLSD\nEXC XNG"
        val notice = items[1].copy(text = text)
        assertEquals(
            "TTN 12/025 (A1234/26) - $text\n9 Dec 12:00Z – 12 Dec 05:10Z",
            NotamDisplay.asText(notice, "TTN", null, now),
        )
    }

    @Test
    fun endedOnesAreLeftOut() {
        // 12/025 ends at 05:10Z
        assertEquals(4, NotamDisplay.current(items, now).size)
        val later = Instant.parse("2026-12-12T05:10:00Z")
        assertEquals(listOf("6/6816", "12/031", "11/014"), NotamDisplay.current(items, later).map { it.number.removePrefix("FDC ") })
    }

    @Test
    fun unverifiedInformationIsMarkedAndKeepsItsKeyword() {
        // As FAA Order JO 7930.2 Appendix A has it: (U) before the keyword
        val item = NotamItem.from(Notam().apply { notamID = "12/9"; text = "(U) RWY 07/25 UNSAFE ABANDONED VEHICLE" }, "TTN")
        assertTrue(item.unverified)
        assertEquals(NotamSubject.RUNWAYS, item.subject)
        assertEquals("(U) RWY 07/25 UNSAFE ABANDONED VEHICLE", item.text)
        assertFalse(NotamItem.from(Notam().apply { notamID = "12/8"; text = "RWY 07/25 CLSD" }, "TTN").unverified)
    }

    @Test
    fun aDiverseVectorAreaIsAProcedure() {
        val fdc = NotamItem.from(
            Notam().apply { classification = "FDC"; notamID = "6/2"; text = "ABQ DVA ALBUQUERQUE INTL SUNPORT, ALBUQUERQUE, NM. RWY 3: HEADING AS ASSIGNED" },
            "ABQ",
        )
        assertEquals(NotamSubject.PROCEDURES, fdc.subject)
        assertEquals(NotamSubject.PROCEDURES, NotamSubject.of("DVA"))
    }

    @Test
    fun plainLanguage() {
        assertEquals(
            "TAXIWAY D HOLDING POSITION SIGN SOUTHEAST SIDE FOR APPROACH END RUNWAY 35 LIGHT UNSERVICEABLE",
            NotamPlainLanguage.decode("TWY D HLDG PSN SIGN SE SIDE FOR APCH END RWY 35 LGT U/S"),
        )
        assertEquals("RUNWAY 14/32 CLOSED EXCEPT TAXIING 30MIN PRIOR PERMISSION REQUIRED 617-561-1919",
            NotamPlainLanguage.decode("RWY 14/32 CLSD EXC TAX 30MIN PPR 617-561-1919"))
        // Idents, coordinates, heights and pairs such as LNAV/VNAV stay as they are
        assertEquals(
            "OBSTACLE CRANE (ASN 2025-ANE-1558-NRA) 422208N0710112W (0.7NM WNW BOS) 183FT (170FT AGL) FLAGGED AND LIGHTED",
            NotamPlainLanguage.decode("OBST CRANE (ASN 2025-ANE-1558-NRA) 422208N0710112W (0.7NM WNW BOS) 183FT (170FT AGL) FLAGGED AND LGTD")
                .replace("(170FT ABOVE GROUND LEVEL)", "(170FT AGL)"),
        )
        // An obstruction study's number stays, even a part that's a contraction, as AGL or PERM is
        assertEquals(
            "OBSTACLE CRANE (ASN 2024-AGL-12377-NRA) 415849N0875621W (1.4NM W ORD) 811FT (150FT ABOVE GROUND LEVEL)",
            NotamPlainLanguage.decode("OBST CRANE (ASN 2024-AGL-12377-NRA) 415849N0875621W (1.4NM W ORD) 811FT (150FT AGL)"),
        )
        assertEquals("67FT MEAN SEA LEVEL (2024-ASO-14465 THROUGH 14468-OE-PERM). RUNWAY 32",
            NotamPlainLanguage.decode("67FT MSL (2024-ASO-14465 THRU 14468-OE-PERM). RWY 32"))
        // Other words joined by hyphens are written out
        assertEquals("TAXIWAY-CENTERLINE-LIGHT UNSERVICEABLE THURSDAY-FRIDAY-SATURDAY",
            NotamPlainLanguage.decode("TWY-CL-LGT U/S THU-FRI-SAT"))
        assertEquals("LNAV/VNAV DA 364/HAT 353", NotamPlainLanguage.decode("LNAV/VNAV DA 364/HAT 353"))
        // FAA Order JO 7930.2: NOT MNT is not monitored, as COND NOT MNT; MNT alone, as MNT CTAF, monitor
        assertEquals("NAVIGATION VOR/DME UNMONITORED", NotamPlainLanguage.decode("NAV VOR/DME NOT MNT"))
        assertEquals("CONDITION UNMONITORED", NotamPlainLanguage.decode("COND NOT MNT"))
        assertEquals("CDN IS THE COORDINATION FACILITY.", NotamPlainLanguage.decode("CDN IS THE CDN FAC."))
        assertEquals("SERVICE TOWER CLOSED MONITOR CTAF 122.8", NotamPlainLanguage.decode("SVC TWR CLSD MNT CTAF 122.8"))
        assertEquals("NAVIGATION VOR/DME RUNWAY 06 OTS/TEST", NotamPlainLanguage.decode("NAV VOR/DME RWY 06 OTS/TEST"))
        assertEquals("SURFACE-400FT ABOVE GROUND LEVEL MONDAY-FRIDAY 1300-2100",
            NotamPlainLanguage.decode("SFC-400FT AGL MON-FRI 1300-2100"))
        assertEquals("RUNWAY 09/27 WORK IN PROGRESS SNOW REMOVAL", NotamPlainLanguage.decode("RWY 09/27 WIP SN REMOVAL"))
        assertEquals(
            "RUNWAY 27 FIELD CONDITION 5/5/5 50 PERCENT 1/8IN DRY SNOW PLOWED AND SWEPT 150FT WIDE 24IN BERMS OBSERVED AT 2612122343.",
            NotamPlainLanguage.decode(
                "RWY 27 FICON 5/5/5 50 PCT 1/8IN DRY SN PLOWED AND SWEPT 150FT WID 24IN BERMS OBS AT 2612122343.",
            ),
        )
    }

    @Test
    fun operatorRequirementsAndDirectRoutesAreSearchableInBothForms() {
        val raw = "ACFT OPR MUST MEET NTL SECURITY RQMNTS. ROUTE DCT KNTL."
        val item = items[2].copy(text = raw)
        assertEquals("AIRCRAFT OPERATORS MUST MEET NATIONAL SECURITY REQUIREMENTS. ROUTE DIRECT KNTL.", item.decodedText)
        assertEquals(raw, item.text)
        assertTrue(NotamDisplay.matches(item, "ntl security rqmnts"))
        assertTrue(NotamDisplay.matches(item, "national security requirements"))
    }

    @Test
    fun checkAndClearanceDeliveryKeepTaxiwayNamesAndFrequencies() {
        val raw = "CK NOTAMS. CTC CD 121.75. TWY CD AND TWY CK CLSD."
        val item = items[1].copy(text = raw)
        assertEquals("CHECK NOTAMS. CONTACT CLEARANCE DELIVERY 121.75. TAXIWAY CD AND TAXIWAY CK CLOSED.", item.decodedText)
        assertEquals(raw, item.text)
        assertTrue(NotamDisplay.matches(item, "ctc cd"))
        assertTrue(NotamDisplay.matches(item, "contact clearance delivery"))
    }

    @Test
    fun changeFilters() {
        val states = listOf(NotamChange.NEW, NotamChange.MODIFIED, null)
        fun selected(vararg changes: NotamChange) = states.filter(changes.toSet()::matchesChange)
        assertEquals(states, selected())
        assertEquals(listOf(NotamChange.NEW), selected(NotamChange.NEW))
        assertEquals(listOf(NotamChange.MODIFIED), selected(NotamChange.MODIFIED))
        assertEquals(NotamChange.entries, selected(NotamChange.NEW, NotamChange.MODIFIED))
    }

    @Test
    fun subtitle() {
        val fetched = now.minusSeconds(200)
        assertEquals("Trenton Mercer Airport · 3 min ago", NotamDisplay.subtitle("Trenton Mercer Airport", fetched, now))
        // While loading, only the name
        assertEquals("Trenton Mercer Airport", NotamDisplay.subtitle("Trenton Mercer Airport", null, now))
        assertEquals("just now", NotamDisplay.subtitle(" ", now.minusSeconds(30), now))
        assertEquals("2 h ago", NotamDisplay.age(now.minusSeconds(2 * 3600 + 120), now))
    }

    @Test
    fun detailsFromTheApi() {
        // As FlightIntel-api sends them: numbers as strings, nulls where none
        val json = """
            [
              {"classification": "DOM", "notamID": "12/060", "location": "CVG", "text": "RWY 18C/36C CLSD",
               "effectiveStart": "2026-12-17T14:00:00.000Z", "effectiveEnd": "2026-12-17T22:00:00.000Z",
               "estimatedEnd": "N", "issued": "2026-12-12T16:27:00.000Z", "lastUpdated": "2026-12-12T16:27:00.000Z",
               "schedule": "Daily:1400-2200~DLY 1400-2200", "selectionCode": "QMRLC", "traffic": "IV",
               "minimumFL": "000", "maximumFL": "999", "coordinates": "3902N08440W", "radius": "5",
               "icaoText": "12/060 NOTAMN\nQ) KZID/QMRLC/IV/NBO/A/000/999/3902N08440W005\nE) RWY 18C/36C CLSD"},
              {"classification": "DOM", "notamID": "12/061", "location": "CVG", "text": "AIRSPACE UAS",
               "effectiveStart": "2026-12-17T14:00:00.000Z", "effectiveEnd": null, "estimatedEnd": "N",
               "issued": "2026-12-12T16:27:00.000Z", "minimumFL": null, "maximumFL": null, "radius": null}
            ]
        """.trimIndent()
        val (rwy, uas) = NotamParser.parse(json.byteInputStream()).map { NotamItem.from(it, "CVG") }
        assertEquals("DLY 1400-2200", rwy.schedule)
        assertEquals(0, rwy.lowerFl)
        assertEquals(999, rwy.upperFl)
        assertEquals(5, rwy.radiusNm)
        assertEquals("IV", rwy.traffic)
        assertEquals(true, rwy.icaoText!!.startsWith("12/060 NOTAMN\nQ) KZID"))
        // The usual levels, traffic and radius say nothing
        assertNull(NotamDisplay.qLineDetails(rwy))
        // None given
        assertNull(uas.lowerFl)
        assertNull(uas.icaoText)
        assertNull(NotamDisplay.qLineDetails(uas))
    }

    @Test
    fun qLineDetails() {
        val base = items[2]
        assertEquals("SFC – FL030 · VFR only · 3 NM radius",
            NotamDisplay.qLineDetails(base.copy(lowerFl = 0, upperFl = 30, traffic = "V", radiusNm = 3)))
        assertEquals("FL180 – UNL · IFR only", NotamDisplay.qLineDetails(base.copy(lowerFl = 180, upperFl = 999, traffic = "I")))
        assertNull(NotamDisplay.qLineDetails(base.copy(lowerFl = 0, upperFl = 999, traffic = "IV", radiusNm = 5)))
        assertEquals("SAT 1730-2359", NotamDisplay.schedule("SAT 1730-2359"))
        assertNull(NotamDisplay.schedule(" "))
    }

    private fun item(qCode: String?, text: String) =
        NotamItem.from(Notam().apply { notamID = "1/1"; selectionCode = qCode; this.text = text }, "TTN")

    @Test
    fun subjectsFromTheQCode() {
        // The Q-code wins over the first word, which abroad may be any word
        assertEquals(NotamSubject.RUNWAYS, item("QMRLC", "RSC 13/31 DRY").subject)
        assertEquals(NotamSubject.AIRSPACE, item("QWULW", "UNMANNED ACFT WILL TAKE PLACE").subject)
        assertEquals(NotamSubject.TAXIWAYS, item("QLXAS", "TWY C CL LGT U/S").subject)
        assertEquals(NotamSubject.TAXIWAYS, item("qmnlc", "APRON 2 CLSD").subject)
        assertEquals(NotamSubject.OBSTACLES, item("QOLAS", "TOWER LGT U/S").subject)
        assertEquals(NotamSubject.NAVAIDS, item("QICAS", "ILS RWY 06 U/S").subject)
        assertEquals(NotamSubject.PROCEDURES, item("QARAU", "ROUTE V16 NOT AVBL").subject)
        assertEquals(NotamSubject.AIRSPACE, item("QACCA", "CLASS D ACT").subject)
        assertEquals(NotamSubject.SERVICES, item("QFUAU", "FUEL NOT AVBL").subject)
        assertEquals(NotamSubject.AERODROME, item("QFALC", "AD CLSD").subject)
        // When it doesn't say, the first word does
        assertEquals(NotamSubject.OBSTACLES, item("QXXXX", "OBST CRANE").subject)
        assertEquals(NotamSubject.RUNWAYS, item(null, "RWY 06/24 CLSD").subject)
        assertEquals(NotamSubject.RUNWAYS, item("Q123", "RWY 06/24 CLSD").subject)
        // Words that start NOTAMs from abroad
        assertEquals(NotamSubject.AIRSPACE, item(null, "UNMANNED ACFT WILL BE RELEASED").subject)
        assertEquals(NotamSubject.PROCEDURES, item(null, "TRIGGER NOTAM - PERM AIRAC AIP AMDT").subject)
        assertEquals(NotamSubject.OTHER, item(null, "CHECKLIST YEAR=2026").subject)
    }

    @Test
    fun badgesFromTheQCode() {
        assertEquals(NotamRestriction.CLOSED, item("QMXLC", "TWY C CLSD").restriction)
        assertEquals(NotamRestriction.OUT_OF_SERVICE, item("QICAS", "ILS RWY 06 U/S").restriction)
        assertEquals(NotamRestriction.ACTIVE, item("QRRCA", "R5002 ACT").restriction)
        assertEquals(NotamRestriction.WORK_IN_PROGRESS, item("QMRHW", "RWY 06/24 WIP").restriction)
        // Closed only to some is limited, whatever the words
        assertEquals(NotamRestriction.LIMITED, item("QMRLT", "RWY 06/24 CLSD TO ACFT WINGSPAN MORE THAN 79FT").restriction)
        // A condition with no badge of its own leaves it to the words
        assertEquals(NotamRestriction.CLOSED, item("QMRXX", "RWY 06/24 CLSD").restriction)
        assertEquals(NotamRestriction.OUT_OF_SERVICE, item("QMRCH", "RWY 06 REIL U/S").restriction)
        // Back to normal: no badge, though the words name what it was
        assertNull(item("QMRAK", "RWY 06/24 PREVIOUSLY CLSD NOW OPEN").restriction)
        assertEquals(true, NotamRestriction.CLOSED.serious)
        assertEquals(false, NotamRestriction.LIMITED.serious)
    }

    @Test
    fun onlySeriousBadgesComeFirst() {
        val start = Instant.parse("2026-12-01T00:00:00Z")
        val base = items[1].copy(restriction = null)
        val older = base.copy(key = "older", start = start, restriction = NotamRestriction.OUT_OF_SERVICE)
        val newer = base.copy(key = "newer", start = start.plusSeconds(3600), restriction = NotamRestriction.LIMITED)
        val arranged = NotamDisplay.arrange(listOf(newer, older), now)
        assertEquals(listOf("older", "newer"), arranged.getValue(NotamSubject.RUNWAYS).map { it.key })
    }

    private fun fdc(text: String) =
        NotamItem.from(Notam().apply { classification = "FDC"; notamID = "6/1"; this.text = text }, "TTN").subject

    @Test
    fun fdcNotamsWithoutTheirKeywordFirst() {
        // As NMS gives them: instrument procedures, with the airport first
        assertEquals(NotamSubject.PROCEDURES, fdc("TRENTON MERCER, TRENTON, NJ. ILS OR LOC RWY 6, AMDT 11... S-ILS 6 DA 440/HAT 254 ALL CATS."))
        assertEquals(NotamSubject.PROCEDURES, fdc("RALEIGH-DURHAM INTL, RALEIGH/DURHAM, NC. BUZZY ONE ARRIVAL. NA EXCEPT FOR ACFT EQUIPPED"))
        assertEquals(NotamSubject.PROCEDURES, fdc("NOME, NOME, AK.\nWONAB ONE RNAV (RNP) DEP...\nAIRPORT MAGNETIC VARIATION REVISED"))
        assertEquals(NotamSubject.PROCEDURES, fdc("U.S. DOD KING SALMON, KING SALMON, AK. HI - VOR Z OR TACAN Z RWY 12, AMDT 5..."))
        assertEquals(NotamSubject.PROCEDURES, fdc("RNAV (RNP) N RWY 29, ORIG...\nPROCEDURE NA."))
        // The keyword after a location
        assertEquals(NotamSubject.PROCEDURES, fdc("AK..ROUTE ZAN.\nV441, V508 SEWAR INT, AK TO DEALS INT, AK NA EXCEPT"))
        assertEquals(NotamSubject.PROCEDURES, fdc("TX..LA..MS..AL..FL..ROUTE NOTICE..GULF OF AMERICA"))
        assertEquals(NotamSubject.AIRSPACE, fdc("FL..AIRSPACE DISNEY WORLD THEME PARK, ORLANDO, FL..TEMPORARY FLIGHT RESTRICTIONS."))
        assertEquals(NotamSubject.AIRSPACE, fdc("ZLA CA, AZ..AIRSPACE U.S. MEXICO BORDER..TEMPORARY FLIGHT RESTRICTIONS."))
        assertEquals(NotamSubject.AIRSPACE, fdc("TX.. FLIGHT RESTRICTION. DALLAS, TEXAS.\n   PURSUANT TO 49 USC 40103(B)"))
        assertEquals(NotamSubject.AIRSPACE, fdc("GAFFNEY, SC..LASER LGT\nDEMONSTRATION WI AN AREA DEFINED AS A .50NM RADIUS OF"))
        assertEquals(NotamSubject.PROCEDURES, fdc("OI95 IAP NATIONWIDE CHILDRENS HOSPITAL, COLUMBUS, OH. COPTER RNAV (GPS) 327 AMDT1"))
        assertEquals(NotamSubject.PROCEDURES, fdc("HPN STAR WESTCHESTER COUNTY, WHITE PLAINS, NY. EEGOR ONE ARRIVAL."))
        assertEquals(NotamSubject.PROCEDURES, fdc("5PN9 SPECIAL IAP UPMC PINNACLE, HARRISBURG, PA. COPTER RNAV (GPS) 078, ORIG-A"))
        // Airways
        assertEquals(NotamSubject.PROCEDURES, fdc("ZME. V321 GRILL, TN MRA: 5100."))
        assertEquals(NotamSubject.PROCEDURES, fdc("ZAN ZAK. V488 CHOKK, AK TO TANANA (TAL) VOR/DME, AK MEA 3300 NORTHEASTBOUND."))
        // Services, as ICAO's Q-codes have them
        assertEquals(NotamSubject.COMMUNICATIONS, fdc("ADS-B, AUTO DEPENDENT SURVEILLANCE REBROADCAST (ADS-R) SERVICES MAY NOT BE AVBL WI AN AREA"))
        assertEquals(NotamSubject.NAVAIDS, fdc("GPS SIGNALS MAY BE UNRELIABLE WI AN AREA DEFINED AS 100NM RADIUS OF 350000N1150000W"))
        // Still other, and only for FDC NOTAMs
        assertEquals(NotamSubject.OTHER, fdc("IR815 CLSD DUE TO OCA ON RTE"))
        assertEquals(NotamSubject.PROCEDURES, fdc("IAP TRENTON MERCER, TRENTON, NJ. RNAV (GPS) RWY 34, ORIG-E..."))
        val dom = NotamItem.from(Notam().apply { classification = "DOM"; notamID = "12/1"; text = "TRENTON MERCER, TRENTON, NJ. AMDT" }, "TTN")
        assertEquals(NotamSubject.OTHER, dom.subject)
    }

    private fun scheduled(schedule: String, key: String = "s", restriction: NotamRestriction? = null) = items[1].copy(
        key = key,
        start = Instant.parse("2026-12-01T00:00:00Z"),
        end = Instant.parse("2027-01-31T00:00:00Z"),
        restriction = restriction,
        schedule = schedule,
        activity = NotamSchedule.parse(schedule, Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2027-01-31T00:00:00Z"), null),
    )

    @Test
    fun scheduledNotams() {
        // now is 12 Dec 04:30Z
        val day = scheduled("DLY 0900-1800")
        assertEquals("Next in 4 h 30 min", NotamDisplay.status(day, now))
        assertEquals(false, NotamDisplay.activeNow(day, now))
        assertEquals(true, NotamDisplay.upcoming(day, now))
        val preview = now.plusSeconds(6 * 3600L)
        assertEquals(false, NotamDisplay.upcoming(day, preview))
        assertEquals(true, NotamDisplay.activeNow(day, preview))
        val night = scheduled("DLY 0000-0600")
        assertEquals("Active for 1 h 30 min", NotamDisplay.status(night, now))
        assertEquals(true, NotamDisplay.activeNow(night, now))
        // Its times in UTC, and the window now or next in UTC or local time
        assertEquals("Schedule: DLY 0900-1800 UTC, next 12 Dec 09:00Z", NotamDisplay.scheduleText(day, null, now))
        assertEquals("Schedule: DLY 0000-0600 UTC, until 12 Dec 01:00 EST",
            NotamDisplay.scheduleText(night, ZoneId.of("America/New_York"), now))
        // A schedule not understood is shown as it is, and the NOTAM as in effect
        val other = scheduled("MON-FRI 1300-2100 EXC HOL")
        assertEquals(null, other.activity)
        assertEquals("Schedule: MON-FRI 1300-2100 EXC HOL", NotamDisplay.scheduleText(other, null, now))
        assertEquals(true, NotamDisplay.activeNow(other, now))
        // A closure outside its hours doesn't come first
        val closedLater = scheduled("DLY 0900-1800", "later", NotamRestriction.CLOSED)
        val closedNow = scheduled("DLY 0000-0600", "now", NotamRestriction.CLOSED)
        val plain = items[1].copy(key = "plain", restriction = null, start = Instant.parse("2026-12-11T00:00:00Z"))
        assertEquals(listOf("now", "plain", "later"),
            NotamDisplay.arrange(listOf(closedLater, plain, closedNow), now).getValue(NotamSubject.RUNWAYS).map { it.key })
    }

    private fun key(key: String, subject: NotamSubject, text: String, restriction: NotamRestriction?,
                    start: String = "2026-12-01T00:00:00Z", end: String? = "2026-12-20T00:00:00Z") =
        items[1].copy(key = key, subject = subject, text = text, restriction = restriction,
            start = Instant.parse(start), end = end?.let { Instant.parse(it) })

    @Test
    fun keyNotamsForTheAirportScreen() {
        // now is 12 Dec 04:30Z
        val rwy = key("rwy", NotamSubject.RUNWAYS, "RWY 06/24 CLSD", NotamRestriction.CLOSED)
        val ils = key("ils", NotamSubject.NAVAIDS, "NAV ILS RWY 06 U/S", NotamRestriction.OUT_OF_SERVICE, end = null)
        val ficon = key("ficon", NotamSubject.RUNWAYS, "RWY 27 FICON 5/5/5 100 PCT WET OBS AT 2612120400.", null)
        val soon = key("soon", NotamSubject.AERODROME, "AD AP CLSD", NotamRestriction.CLOSED, start = "2026-12-12T20:00:00Z")
        // Not key: a taxiway, a limit, later than a day, and ended
        val twy = key("twy", NotamSubject.TAXIWAYS, "TWY A CLSD", NotamRestriction.CLOSED)
        val limited = key("limited", NotamSubject.RUNWAYS, "RWY 06/24 CLSD TO ACFT WINGSPAN MORE THAN 79FT", NotamRestriction.LIMITED)
        val later = key("later", NotamSubject.RUNWAYS, "RWY 16/34 CLSD", NotamRestriction.CLOSED, start = "2026-12-15T00:00:00Z")
        val ended = key("ended", NotamSubject.RUNWAYS, "RWY 16/34 CLSD", NotamRestriction.CLOSED, end = "2026-12-12T00:00:00Z")
        // Scheduled: active now, and not until tomorrow night
        val nightly = scheduled("DLY 0000-0600", "nightly", NotamRestriction.CLOSED)
        // An outage of the runway's lights, after its closure
        val papi = key("papi", NotamSubject.RUNWAYS, "RWY 23 PAPI U/S", NotamRestriction.OUT_OF_SERVICE)
        val daily = scheduled("DLY 0900-1800", "daily", NotamRestriction.CLOSED)
        assertEquals(true, NotamDisplay.matches(rwy, "rwy 06"))
        assertEquals(true, NotamDisplay.matches(rwy, "Runway"))
        assertEquals(false, NotamDisplay.matches(rwy, "taxiway"))
        val key = NotamDisplay.keyNotams(listOf(papi, ficon, twy, soon, limited, later, ended, ils, rwy, nightly, daily), now)
        // Applying now first: closures, then outages, then field conditions, by subject; then the soonest
        assertEquals(listOf("rwy", "nightly", "papi", "ils", "ficon", "daily", "soon"), key.map { it.key })

        assertEquals("Ends in 7 d", NotamDisplay.keyStatus(rwy, null, now))
        // A field condition report: its summary, and how old it is
        val report = ficon.copy(fieldCondition = NotamFieldCondition.parse(ficon.text))
        assertEquals("RWY 27: 5/5/5, 100% wet", NotamDisplay.keyText(report))
        assertEquals("Observed 30 min ago", NotamDisplay.keyStatus(report, null, now))
        // On its NOTAM, only when it was observed: the text says the conditions
        assertEquals("Observed 12 Dec 04:00Z, 30 min ago", NotamDisplay.fieldConditionObserved(report, null, now))
        assertEquals(null, NotamDisplay.fieldConditionObserved(rwy, null, now))
        assertEquals(null, NotamDisplay.keyText(rwy))
        assertEquals("Permanent", NotamDisplay.keyStatus(ils, null, now))
        assertEquals("Active for 1 h 30 min", NotamDisplay.keyStatus(nightly, null, now))
        assertEquals("From 12 Dec 09:00Z", NotamDisplay.keyStatus(daily, null, now))
        assertEquals("From 12 Dec 15:00 EST", NotamDisplay.keyStatus(soon, ZoneId.of("America/New_York"), now))
        // Not the lights of signs or taxiways, but a closure that names a taxiway
        val sign = key("sign", NotamSubject.RUNWAYS, "RWY 04R HLDG PSN SIGN S SIDE LGT U/S", NotamRestriction.OUT_OF_SERVICE)
        val twyLights = key("twyl", NotamSubject.RUNWAYS, "RWY 22L TWY B CL LGT U/S", NotamRestriction.OUT_OF_SERVICE)
        val crossing = key("xing", NotamSubject.RUNWAYS, "RWY 04/22 CLSD EXC XNG AT TWY A", NotamRestriction.CLOSED)
        assertEquals(listOf("xing", "papi"), NotamDisplay.keyNotams(listOf(sign, twyLights, papi, crossing), now).map { it.key })
        val many = (1..9).map { key("r$it", NotamSubject.RUNWAYS, "RWY $it CLSD", NotamRestriction.CLOSED) }
        assertEquals(many, NotamDisplay.keyNotams(many, now))
    }
}
