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

import com.nadmm.airports.notams.Notam
import com.nadmm.airports.notams.NotamResult
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportNotamsTest {
    private val now = Instant.parse("2026-12-12T04:30:00Z")
    private val local = ZoneId.of("America/New_York")

    private fun notice(
        body: String = "RWY 06/24 CLSD", from: Long = -60, until: Long = 3600,
    ) = Notam().apply {
        text = body
        effectiveStart = now.plusSeconds(from).atOffset(ZoneOffset.UTC)
        effectiveEnd = now.plusSeconds(until).atOffset(ZoneOffset.UTC)
    }

    private fun feed(vararg notices: Notam) =
        AirportNotams.from(NotamResult.Loaded(notices.toList(), now), "TTN", null)

    @Test fun airportTitleUsesIcaoButTheLookupAndVisitUseFaaAndThePublishedLocation() {
        val field = AirportListDataModel(
            "12345.*A", "KTTN", "TTN", "Trenton Mercer", "Trenton", "NJ", "PU", "Y", "O",
            213f, "", "", "", latitude = 40.27, longitude = -74.81,
        )
        val target = requireNotNull(field.notamTarget(local))
        assertEquals("KTTN", target.displayCode)
        assertEquals("KTTN · Trenton Mercer", target.mapLabel)
        assertEquals("TTN", target.location)
        assertEquals("TTN", target.seenKey)
        assertEquals(local, target.displayZone(true))
        assertNull(target.displayZone(false))
        assertEquals(40.27, requireNotNull(target.airport).latitude, 0.001)
        assertEquals("TTN", field.copy(icao = " ").notamTarget(null)?.displayCode)
        assertNull(field.copy(latitude = null).notamTarget(null)?.airport)
        assertNull(field.copy(longitude = 181.0).notamTarget(local)?.airport)
        assertNull(field.copy(faa = "").notamTarget(local))
    }

    @Test fun incompleteNavaidKeysNeverBecomeAirportRequests() {
        val station = AirportDestination.Navaid(14L, "JFK", "VOR/DME", "Kennedy")
        val target = requireNotNull(station.notamTarget())
        assertEquals("JFK/NAVAIDS/VOR/DME", target.seenKey)
        assertEquals(station.ident, target.displayCode)
        assertEquals(station.name, target.name)
        assertNull(station.copy(type = "  ").notamTarget())
        assertNull(station.copy(ident = "").notamTarget())
    }

    @Test fun aLatePreviewCannotOverwriteNewerFullListData() {
        val old = NotamResult.Loaded(listOf(notice("RWY 06/24 CLSD")), now)
        val new = NotamResult.Loaded(listOf(notice("RWY 16/34 CLSD")), now.plusSeconds(30))
        val refreshed = AirportNotams.from(new, "TTN", AirportNotams.from(old, "TTN", null))
        val late = AirportNotams.from(old.copy(error = "Offline"), "TTN", refreshed)
        assertEquals("RUNWAY 16/34 CLOSED", late.preview(now, null).rows.single().text)
        assertFalse(late.preview(now, null).failed)
    }

    @Test fun airportJumpUsesTheFullFeedsUniquePublishedIdentifier() {
        val runway = notice().apply { classification = "DOM"; notamID = "12/123" }
        val unrelated = notice("TWY A CLSD").apply { classification = "DOM"; notamID = "12/123" }
        assertEquals("DOM:12/123", feed(runway).preview(now, null).rows.single().key)
        assertNull(feed(runway, unrelated).preview(now, null).rows.single().key)
        assertNull(feed(notice()).preview(now, null).rows.single().key)
    }

    @Test fun keyNoticeLinksFollowTheirRunwaysWhenThePreviewChangesOrder() {
        val upcoming = notice("RWY 10/28 CLSD", 3600, 7200).apply {
            classification = "DOM"
            notamID = "12/101"
        }
        val active = notice().apply {
            classification = "DOM"
            notamID = "12/102"
        }
        val rows = feed(upcoming, active).preview(now, null).rows
        assertEquals(
            listOf("RUNWAY 06/24 CLOSED" to "DOM:12/102", "RUNWAY 10/28 CLOSED" to "DOM:12/101"),
            rows.map { it.text to it.key },
        )
    }

    @Test fun livePreviewDecodesActiveFirstAndReevaluatesBothEdgesOfTheWindow() {
        val feed = feed(
            notice("RWY 10/28 CLSD", 3600, 7200), notice("TWY A CLSD"),
            notice("RWY 12/30 CLSD", 86460, 90000), notice(), notice("RWY 09/27 CLSD", -600, 0),
        )
        val first = feed.preview(now, null)
        assertFalse(first.failed)
        assertEquals(listOf(
            KeyNotam("RUNWAY 06/24 CLOSED", "Active · Ends in 1 h"),
            KeyNotam("RUNWAY 10/28 CLOSED", "Upcoming · From 12 Dec 05:30Z"),
        ), first.rows)
        val minuteLater = feed.preview(now.plusSeconds(60), local)
        assertEquals("Active · Ends in 59 min", minuteLater.rows.first().timing)
        assertEquals("Upcoming · From 12 Dec 00:30 EST", minuteLater.rows[1].timing)
        assertEquals("RUNWAY 12/30 CLOSED", minuteLater.rows.last().text)
        assertEquals("RUNWAY 10/28 CLOSED", feed.preview(now.plusSeconds(3600), null).rows.first().text)
        assertTrue(feed.preview(now.plusSeconds(90000), null).rows.isEmpty())
    }

    @Test fun keepScheduledOutagesAndUncertainSchedulesDistinctFromFinalExpiration() {
        val scheduled = notice(until = 86400).apply { schedule = "DLY 0900-1800" }
        val other = notice().apply { schedule = "MON-FRI 1300-2100 EXC HOL" }
        val feed = feed(scheduled, other)
        assertEquals(listOf("Check schedule · MON-FRI 1300-2100 EXC HOL", "Upcoming · From 12 Dec 09:00Z"),
            feed.preview(now, null).rows.map { it.timing })
        assertEquals("Active for 8 h", feed.preview(Instant.parse("2026-12-12T10:00:00Z"), null).rows.single().timing)
        assertEquals("Active · Est. end in 1 h",
            feed(notice().apply { estimatedEnd = "Y" }).preview(now, null).rows.single().timing)
    }

    @Test fun uppercasePreviewIgnoresRunwayNumbersAndPunctuationButRequiresUppercaseLetters() {
        val closure = feed(notice()).preview(now, null).rows.single()
        assertTrue(closure.isUppercase)
        assertFalse(closure.copy(text = "RWY 27: 5/5/5, 100% wet").isUppercase)
        assertFalse(closure.copy(text = "06/24").isUppercase)
    }

    @Test fun runwayConditionsKeepTheirSummaryAndObservationAge() {
        val item = notice("RWY 27 FICON 5/5/5 100 PCT WET OBS AT 2612120400.")
        val row = feed(item).preview(now, local).rows.single()
        assertEquals(KeyNotam("RWY 27: 5/5/5, 100% wet", "Active · Observed 30 min ago"), row)
        item.effectiveStart = now.plusSeconds(60).atOffset(ZoneOffset.UTC)
        assertEquals("Upcoming · From 12 Dec 04:31Z", feed(item).preview(now, null).rows.single().timing)
    }

    @Test fun estimatedEndRemainsLabeledOutsideTheCountdownWindow() {
        val item = notice(until = 31L * 86400).apply { estimatedEnd = "Y" }
        assertEquals("Active · Est. end 12 Jan 2027 04:30Z", feed(item).preview(now, null).rows.single().timing)
    }

    @Test fun keyNoticeSwitchesFromLocalDateToDaysAndThenDaysAndHours() {
        val notices = feed(notice(until = 10L * 86400).apply { estimatedEnd = "Y" })
        fun timing(seconds: Long) = notices.preview(now.plusSeconds(seconds), local).rows.single().timing
        assertEquals("Active · Est. end 21 Dec 23:30 EST", timing(0))
        assertEquals("Active · Est. end in 9 d", timing(1))
        assertEquals("Active · Est. end in 3 d", timing(7L * 86400))
        assertEquals("Active · Est. end in 2 d 23 h", timing(7L * 86400 + 1))
    }

    @Test fun failedRefreshRetainsTheOriginalTimestampUntilSuccessfulEmptyResponse() {
        val failed = NotamResult.Failed("offline")
        val unavailable = AirportNotams.from(failed, "TTN", null).preview(now, local)
        assertTrue(unavailable.failed)
        assertTrue(unavailable.rows.isEmpty())
        assertNull(unavailable.savedAt)
        val saved = AirportNotams.from(NotamResult.Loaded(listOf(notice()), now, "offline"), "TTN", null)
        val reopened = AirportNotams.from(NotamResult.Loaded(listOf(notice()), now), "TTN", saved)
        assertTrue(reopened.preview(now, null).failed)
        val retried = AirportNotams.from(failed, "TTN", reopened)
        val preview = retried.preview(now.plusSeconds(120), local)
        assertTrue(preview.failed)
        assertEquals("11 Dec 23:30 EST", preview.savedAt)
        assertEquals("Active · Ends in 58 min", preview.rows.single().timing)
        val expired = retried.preview(now.plusSeconds(3600), null)
        assertTrue(expired.rows.isEmpty())
        assertEquals("12 Dec 04:30Z", expired.savedAt)
        val fresh = AirportNotams.from(NotamResult.Loaded(emptyList(), now.plusSeconds(180)), "TTN", retried)
        assertEquals(KeyNotams(emptyList(), false, null), fresh.preview(now.plusSeconds(180), null))
    }
}
