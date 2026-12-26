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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AirportAttendanceTest {
    @Test fun singleStatusFitsTheAttendanceRow() {
        for ([published, display] in mapOf(
            "ALL/ALL/ALL" to "24 hours daily",
            "UNATNDD" to "Unattended",
            "UNATTENDED" to "Unattended",
            "IREG" to "Irregular",
            "ON CALL" to "On call",
        )) {
            assertEquals(published, display, AirportAttendance(listOf(published), emptyList()).summary)
        }
        assertFalse(otherAirportDetails.any { it.title == "Attendance" })
    }

    @Test fun publishedWeekdayAndSeasonalSchedulesStayInSequence() {
        val homer = AirportAttendance(listOf("NOV-MAR/ALL/0400-2100", "APR-OCT/ALL/0600-2100"), emptyList())
        assertNull(homer.summary)
        assertEquals(listOf(
            AttendanceSchedule("Nov–Mar · Daily", "04:00–21:00"),
            AttendanceSchedule("Apr–Oct · Daily", "06:00–21:00"),
        ), homer.schedules)
        val oshkosh = AirportAttendance(listOf("ALL/MON-FRI/0700-1900", "ALL/SAT-SUN/0800-1700"), emptyList())
        assertEquals(listOf(
            AttendanceSchedule("Mon–Fri", "07:00–19:00"),
            AttendanceSchedule("Sat–Sun", "08:00–17:00"),
        ), oshkosh.schedules)
        assertEquals(AttendanceSchedule("Mon–Fri", "07:30–16:00"), attendanceSchedule("ALL/MON-FRI/0730-1600"))
        assertEquals(AttendanceSchedule("Daily", "06:00–20:00"), attendanceSchedule("ALL/ALL/0600-2000"))
    }

    @Test fun seasonalDaysAndExceptionsRemainWithTheirHours() {
        assertEquals(
            AttendanceSchedule("16 Aug–14 May · Mon–Thu", "05:30–18:00"),
            attendanceSchedule("AUG 16 - MAY 14/MON-THUR/0530-1800"),
        )
        assertEquals(
            AttendanceSchedule("Jul–Aug · Sat–Sun", "10:00–20:30"),
            attendanceSchedule("JUL-AUG/SAT-SUN/1000-2030"),
        )
        assertEquals(
            AttendanceSchedule("Oct–Apr · Sun", "Unattended"),
            attendanceSchedule("OCT-APR/SUN/UNATNDD"),
        )
        assertEquals(AttendanceSchedule("Nov–Apr", "Unattended"), attendanceSchedule("NOV-APR/UNATNDD/"))
        assertEquals(AttendanceSchedule("Jun–Sep · Daily", "24 hours"), attendanceSchedule("JUNE-SEPT/ALL/ALL"))
        assertEquals(AttendanceSchedule("Mon–Fri", "08:00–17:00"), attendanceSchedule("ALL/MON - FRI/0800 - 1700"))
    }

    @Test fun nonconsecutiveMonthsAndDaysRemainDistinctFromRanges() {
        assertEquals(
            AttendanceSchedule("Apr & Oct · Daily", "08:00–18:00"), attendanceSchedule("APR & OCT/ALL/0800-1800"),
        )
        assertEquals(AttendanceSchedule("Apr–Oct · Daily", "08:00–18:00"), attendanceSchedule("APR-OCT/ALL/0800-1800"))
        assertEquals(AttendanceSchedule("Mon & Fri", "08:00–16:30"), attendanceSchedule("ALL/MON&FRI/0800-1630"))
        assertEquals(
            AttendanceSchedule("Sat–Sun & Holidays", "06:00–22:00"), attendanceSchedule("ALL/SAT-SUN & HOLS/0600-2200"),
        )
    }

    @Test fun repeatingAStatusDoesNotInventDaysOrHideASeason() {
        assertEquals(AttendanceSchedule(null, "Unattended"), attendanceSchedule("/ /UNATNDD"))
        assertEquals(AttendanceSchedule(null, "Irregular"), attendanceSchedule("IREG/IREG/IREG"))
        assertEquals(AttendanceSchedule("Nov–Mar", "Irregular"), attendanceSchedule("NOV-MAR/IREG/IREG"))
        assertEquals(AttendanceSchedule("Dec–Apr", "Unattended"), attendanceSchedule("DEC-APR/ /UNATNDD"))
    }

    @Test fun timeZonesMidnightAndOvernightSchedulesKeepEveryQualifier() {
        val remarks = listOf("FOR SVCS AFTER HRS CALL MGR", "EXC HOL")
        val aberdeen = AirportAttendance(listOf("ALL/MON-FRI/0330-2400L"), remarks)
        assertNull(aberdeen.summary)
        assertEquals(AttendanceSchedule("Mon–Fri", "03:30–24:00L"), aberdeen.schedules.single())
        assertEquals(remarks, aberdeen.remarks)
        for ([source, hours] in mapOf(
            "0730L-1630L" to "07:30L–16:30L",
            "2100-0230Z++" to "21:00–02:30Z++",
            "1400-2200Z++ UTC-5(-4DT)" to "14:00–22:00Z++ UTC-5(-4DT)",
            "1330-2300Z EXC HOL" to "13:30–23:00Z EXC HOL",
            "0800-1700, CLSD HOLS" to "08:00–17:00, CLSD HOLS",
            "0700-0000" to "07:00–00:00",
        )) {
            assertEquals(source, AttendanceSchedule("Daily", hours), attendanceSchedule("ALL/ALL/$source"))
        }
    }

    @Test fun daylightAndOnCallHoursDoNotImplyFixedClockTimes() {
        for ([source, hours] in mapOf(
            "DALGT" to "Daylight hours",
            "SR-SS" to "Sunrise–Sunset",
            "0800-DUSK" to "08:00–Dusk",
            "DAWN-DUSK" to "Dawn–Dusk",
            "ON CALL" to "On call",
            "IREG" to "Irregular",
        )) {
            assertEquals(source, AttendanceSchedule("Daily", hours), attendanceSchedule("ALL/ALL/$source"))
        }
    }

    @Test fun malformedAndFreeTextSchedulesStayReadableWithoutGuessing() {
        for (text in listOf(
            "ALL", "ALL/ALL/", "ALL/ /0700-1600", "ALL/MON-FRI/", "SAT/SUN/HOL/CLSD",
            "OCT 1 TO FEB 28/29/FRI/SR OR 1345Z++", "ALL/S-S/0800-1700", "31 FEB-MAR/SAT/0700-1800",
            "ATTENDED DURG SKED TRNG", "UNATNDD; CALL MGR", "ALL/IREG/ON CALL",
        )) assertEquals(text, AttendanceSchedule(null, text), attendanceSchedule(text))
        for (hours in listOf("ON CALL ONLY 555-0100", "0760-2300", "2400-2500", "SR OR 1345Z++", "0700-1900XYZ")) {
            assertEquals(hours, attendanceSchedule("ALL/ALL/$hours").hours)
        }
    }

    @Test fun notesSurviveWithoutSchedulesAndUnknownIsDistinctFromUnattended() {
        val remarks = listOf("OPR BY REQUEST")
        val notesOnly = AirportAttendance(emptyList(), remarks)
        assertNull(notesOnly.summary)
        assertEquals(remarks, notesOnly.remarks)
        assertEquals("Not listed", AirportAttendance(emptyList(), emptyList()).summary)
        assertEquals("Unavailable", AirportAttendance(null, remarks).summary)
        assertEquals(remarks, AirportAttendance(null, remarks).remarks)
        val mixed = AirportAttendance(listOf("IREG", "EXCP HOL"), remarks)
        assertNull(mixed.summary)
        assertEquals(listOf("Irregular", "EXCP HOL"), mixed.schedules.map { it.hours })
    }
}
