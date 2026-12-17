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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** With schedules as NOTAMs give them, in UTC */
class NotamScheduleTest {
    private fun at(text: String) = Instant.parse(text)
    private val start = at("2026-12-13T00:00:00Z")
    private val end = at("2027-01-31T00:00:00Z")
    private fun parse(text: String, start: Instant = this.start, end: Instant? = this.end, position: NotamPosition? = null) =
        NotamSchedule.parse(text, start, end, position)

    private fun window(text: String, now: String, position: NotamPosition? = null) =
        parse(text, position = position)!!.windowAt(at(now))

    @Test
    fun overnightPreviewBoundaries() {
        val active = window("DLY 2300-0200", "2026-12-14T01:00:00Z")!!
        assertEquals(true, active.contains(at("2026-12-13T23:00:00Z")))
        assertEquals(false, active.contains(at("2026-12-14T02:00:00Z")))
    }

    @Test
    fun dailyTimes() {
        // In the window, and before it
        assertEquals(NotamWindow(at("2026-12-14T09:00:00Z"), at("2026-12-14T18:00:00Z")),
            window("DLY 0900-1800", "2026-12-14T12:00:00Z"))
        assertEquals(NotamWindow(at("2026-12-15T09:00:00Z"), at("2026-12-15T18:00:00Z")),
            window("0900-1800", "2026-12-14T22:00:00Z"))
        // Past midnight, still active the next morning
        assertEquals(NotamWindow(at("2026-12-13T15:00:00Z"), at("2026-12-14T00:30:00Z")),
            window("DAILY 1500-0030", "2026-12-14T00:10:00Z"))
        // As NMS gives some, HHMM/HHMM, and spaced
        assertTrue(window("1100/2200", "2026-12-14T12:00:00Z")!!.contains(at("2026-12-14T12:00:00Z")))
        assertTrue(window("DLY 1100 - 2200", "2026-12-14T12:00:00Z")!!.contains(at("2026-12-14T12:00:00Z")))
        // Two a day
        assertEquals(at("2026-12-14T13:00:00Z"), window("DLY 0800-1000 1300-1500", "2026-12-14T11:00:00Z")!!.start)
        // DLY BTN
        assertEquals(at("2026-12-14T13:00:00Z"), window("DLY BTN 1300-1500", "2026-12-14T11:00:00Z")!!.start)
    }

    @Test
    fun weekdays() {
        // Saturday 19 Dec: MON-FRI's next is Monday 21st
        assertEquals(at("2026-12-21T13:00:00Z"), window("MON-FRI 1300-2100", "2026-12-19T12:00:00Z")!!.start)
        assertEquals(at("2026-12-19T17:30:00Z"), window("SAT 1730-2359", "2026-12-19T12:00:00Z")!!.start)
        // Each part its own days
        val text = "MON-FRI 1300-2100, SAT 1500-1800"
        assertEquals(at("2026-12-19T15:00:00Z"), window(text, "2026-12-19T12:00:00Z")!!.start)
        // A range that wraps the week
        assertEquals(at("2026-12-19T10:00:00Z"), window("FRI-MON 1000-1200", "2026-12-19T09:00:00Z")!!.start)
    }

    @Test
    fun dates() {
        // Dates in the start's month, running on into the next as they wrap
        assertEquals(at("2026-12-29T17:00:00Z"), window("29 1700-0100, 31 1800-0200", "2026-12-20T00:00:00Z")!!.start)
        assertEquals(at("2026-12-31T18:00:00Z"), window("29 1700-0100, 31 1800-0200", "2026-12-30T05:00:00Z")!!.start)
        assertEquals(at("2026-12-15T11:00:00Z"), window("15-17 1100-2300", "2026-12-14T00:00:00Z")!!.start)
        assertEquals(at("2027-01-02T05:00:00Z"), window("28-30 0500-0600 02-03 0500-0600", "2026-12-31T00:00:00Z")!!.start)
        // With months
        assertEquals(at("2027-01-05T00:00:00Z"),
            window("DEC 01-30 0000-0300 0500-2359, JAN 05-08 0000-0300", "2026-12-31T00:00:00Z")!!.start)
        assertEquals(at("2026-12-30T05:00:00Z"), window("DEC 29-JAN 02 0500-0600", "2026-12-30T04:00:00Z")!!.start)
    }

    @Test
    fun aroundTheDay() {
        // H24 on its days
        assertEquals(NotamWindow(at("2026-12-19T00:00:00Z"), at("2026-12-20T00:00:00Z")),
            window("SAT H24", "2026-12-19T12:00:00Z"))
        // Sunrise to sunset at Trenton: about 12:10Z to 21:35Z in mid December
        val ttn = NotamPosition(40.2767, -74.8135)
        val day = window("SR-SS", "2026-12-14T15:00:00Z", ttn)!!
        assertTrue("${day.start}", day.start.isAfter(at("2026-12-14T12:00:00Z")) && day.start.isBefore(at("2026-12-14T12:25:00Z")))
        assertTrue("${day.end}", day.end.isAfter(at("2026-12-14T21:25:00Z")) && day.end.isBefore(at("2026-12-14T21:45:00Z")))
        // Night: sunset to sunrise
        assertTrue(window("SS-SR", "2026-12-14T23:00:00Z", ttn)!!.contains(at("2026-12-14T23:00:00Z")))
        // Without a position, sunrise can't be known
        assertNull(parse("SR-SS"))
    }

    @Test
    fun withinTheNotamsPeriod() {
        // The first day's window starts when the NOTAM does
        val late = parse("DLY 0900-1800", start = at("2026-12-13T12:00:00Z"))!!
        assertEquals(NotamWindow(at("2026-12-13T12:00:00Z"), at("2026-12-13T18:00:00Z")), late.windowAt(at("2026-12-13T12:30:00Z")))
        // None after the NOTAM ends
        val short = parse("DLY 0900-1800", end = at("2026-12-14T00:00:00Z"))!!
        assertNull(short.windowAt(at("2026-12-13T19:00:00Z")))
    }

    @Test
    fun daysAloneAndWindowsGivenOutright() {
        // Weekdays without times: all day
        assertEquals(NotamWindow(at("2026-12-21T00:00:00Z"), at("2026-12-22T00:00:00Z")),
            window("MON TUE WED THU FRI", "2026-12-19T12:00:00Z"))
        assertEquals(at("2026-12-22T07:00:00Z"), window("EVERY TUE 0700-1100", "2026-12-19T12:00:00Z")!!.start)
        // YYMMDDhhmm TO YYMMDDhhmm
        val text = "2612131900 TO 2612141100     2612141900 TO 2612151100"
        assertEquals(NotamWindow(at("2026-12-14T19:00:00Z"), at("2026-12-15T11:00:00Z")), window(text, "2026-12-14T12:00:00Z"))
        assertNull(parse("2612131900 TO 2612141100 EXC SUN"))
    }

    @Test
    fun whatIsNotUnderstood() {
        assertNull(parse("MON-FRI 1300-2100 EXC HOL"))
        assertNull(parse("SR MINUS30-SS PLUS30", position = NotamPosition(40.0, -75.0)))
        assertNull(parse("WHEN ACTIVE"))
        assertNull(parse("2500-2600"))
        assertNull(parse(""))
    }
}
