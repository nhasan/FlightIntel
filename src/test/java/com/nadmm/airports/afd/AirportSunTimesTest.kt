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
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.abs

class AirportSunTimesTest {
    private fun times(lat: Double, lon: Double, zone: String?, date: String) =
        requireNotNull(airportSunTimes(lat, lon, zone?.let(ZoneId::of), LocalDate.parse(date)))

    private fun trenton(date: String) = times(40.276694, -74.813472, "America/New_York", date)
    private fun barrow(date: String) = times(71.284861, -156.768583, "America/Anchorage", date)
    private fun AirportSunTimes.at(time: String) = date.atTime(LocalTime.parse(time)).atZone(zone ?: ZoneOffset.UTC).toInstant()

    // USNO Complete Sun and Moon Data for One Day, using airport coordinates and the offset at each event.
    // https://aa.usno.navy.mil/data/RS_OneDay
    private fun AirportSunTimes.check(vararg events: Pair<SolarEvent, String>) {
        assertEquals(events.map { it.first }, today.map { it.event })
        for ([crossing, expected] in today.zip(events)) {
            val difference = Duration.between(at(expected.second), crossing.time)
            assertTrue("$date $crossing expected $expected", abs(difference.seconds) <= 60)
        }
    }

    private fun AirportSunTimes.checkDay(dawn: String, rise: String, set: String, dusk: String) = check(
        SolarEvent.DAWN to dawn, SolarEvent.RISE to rise, SolarEvent.SET to set, SolarEvent.DUSK to dusk,
    )

    @Test fun solarEventsFollowTheAirportDateAndOffsetOnBothDstChangeDates() {
        trenton("2026-06-21").checkDay("04:57", "05:30", "20:32", "21:06")
        trenton("2026-12-25").checkDay("06:49", "07:20", "16:39", "17:09")
        trenton("2026-03-08").checkDay("06:55", "07:22", "18:59", "19:26")
        trenton("2026-11-01").checkDay("06:01", "06:29", "16:56", "17:24")
        times(33.434278, -112.011583, "America/Phoenix", "2026-07-10").checkDay("04:58", "05:27", "19:40", "20:09")
    }

    @Test fun airportDayCanContainEventsOnThePreviousOrFollowingUtcDate() {
        val sf = times(37.618806, -122.375417, "America/Los_Angeles", "2026-06-21")
        sf.checkDay("05:17", "05:48", "20:34", "21:06")
        assertEquals(sf.date.plusDays(1), sf.horizon.last().time.atZone(ZoneOffset.UTC).toLocalDate())
        val guam = times(13.483952, 144.797129, "Pacific/Guam", "2026-12-25")
        guam.checkDay("06:17", "06:41", "18:01", "18:24")
        assertEquals(guam.date.minusDays(1), guam.horizon.first().time.atZone(ZoneOffset.UTC).toLocalDate())
        val shemya = times(52.712258, 174.113589, "America/Adak", "2026-06-21")
        shemya.check(
            SolarEvent.DUSK to "00:42", SolarEvent.DAWN to "06:08",
            SolarEvent.RISE to "06:59", SolarEvent.SET to "23:52",
        )
    }

    @Test fun nightBoundariesAreInclusiveAtTheStartAndExclusiveAtTheEnd() {
        val day = trenton("2026-06-21")
        val [dawn, rise, set, dusk] = day.today.map { it.time }
        val end = rise.minusSeconds(3600)
        val start = set.plusSeconds(3600)
        assertEquals(NightPeriod(true, dawn), day.logging(dawn.minusSeconds(1)))
        assertEquals(NightPeriod(false, dusk), day.logging(dawn))
        assertEquals(NightPeriod(true, end), day.passengerWindow(end.minusSeconds(1)))
        assertEquals(NightPeriod(false, start), day.passengerWindow(end))
        assertTrue(day.logging(dusk).active)
        assertEquals(NightPeriod(false, start), day.passengerWindow(dusk))
        val nextDay = trenton("2026-06-22")
        val nextDawn = nextDay.today.first().time
        val nextEnd = nextDay.horizon.first().time.minusSeconds(3600)
        assertEquals(NightPeriod(true, nextDawn), day.logging(start))
        assertEquals(NightPeriod(true, nextEnd), day.passengerWindow(start))
        assertEquals(day.passengerWindow(start), nextDay.passengerWindow(nextDay.at("00:00")))
    }

    @Test fun beforeAndAfterMidnightUseTheSameNextTransitionAcrossDstAndNewYear() {
        for (date in listOf("2026-03-08", "2026-11-01", "2027-01-01")) {
            val day = trenton(date)
            val yesterday = trenton(day.date.minusDays(1).toString())
            val midnight = day.at("00:00")
            val before = midnight.minusSeconds(60)
            assertEquals(yesterday.logging(before), day.logging(midnight))
            assertEquals(yesterday.passengerWindow(before), day.passengerWindow(midnight))
            assertEquals(day.horizon.first().time.minusSeconds(3600), day.passengerWindow(midnight)?.nextChange)
        }
    }

    @Test fun midnightSunAndPolarNightDoNotUseMissingSunriseAsAProxyForNight() {
        val june = barrow("2026-06-21")
        june.check()
        assertTrue(june.aboveHorizonAtStart)
        assertEquals(NightPeriod(false, null), june.logging(june.at("00:00")))
        assertEquals(NightPeriod(false, null), june.passengerWindow(june.at("12:00")))
        val december = barrow("2026-12-21")
        december.check(SolarEvent.DAWN to "11:56", SolarEvent.DUSK to "14:55")
        assertFalse(december.aboveHorizonAtStart)
        assertTrue(december.logging(december.at("11:30")).active)
        assertFalse(december.logging(december.at("12:30")).active)
        assertTrue(december.logging(december.at("15:30")).active)
        assertNull(december.passengerWindow(december.at("12:30")))
    }

    @Test fun afterMidnightSunsetCanCreateANarrowPassengerWindowWithoutCivilNight() {
        val fairbanks = times(64.815356, -147.856667, "America/Anchorage", "2026-06-21")
        fairbanks.check(SolarEvent.SET to "00:47", SolarEvent.RISE to "02:59")
        assertFalse(fairbanks.logging(fairbanks.at("01:55")).active)
        assertTrue(requireNotNull(fairbanks.passengerWindow(fairbanks.at("01:55"))).active)
        assertFalse(requireNotNull(fairbanks.passengerWindow(fairbanks.at("03:00"))).active)
        val short = barrow("2026-05-10")
        short.check(SolarEvent.SET to "01:48", SolarEvent.RISE to "02:58")
        assertEquals(NightPeriod(false, null), short.passengerWindow(short.at("02:20")))
    }

    @Test fun lastShortWindowOfTheSeasonIsNotDescribedAsMissingForTheWholeDay() {
        val day = barrow("2026-05-08")
        day.check(SolarEvent.SET to "01:16", SolarEvent.RISE to "03:30")
        val early = AirportSunDisplay(day, day.at("02:20"), true)
        assertEquals("Window active", early.passenger.status)
        val later = AirportSunDisplay(day, day.at("12:00"), true)
        assertEquals("Outside window", later.passenger.status)
        assertNull(later.passenger.change)
        assertTrue(later.summary.startsWith("Sunset "))
        assertTrue(later.summary.contains(" · Sunrise "))
        assertTrue(later.notes.contains("No civil dawn or dusk today"))
    }

    @Test fun missingSunriseOrSunsetDoesNotInventTheOtherBoundaryOfAPolarNight() {
        val lastSet = barrow("2026-11-18")
        val firstRise = barrow("2026-01-22")
        assertTrue(requireNotNull(lastSet.passengerWindow(lastSet.at("08:00"))).active)
        assertNull(lastSet.passengerWindow(lastSet.at("17:00")))
        assertNull(firstRise.passengerWindow(firstRise.at("08:00")))
        assertTrue(requireNotNull(firstRise.passengerWindow(firstRise.at("17:00"))).active)
    }

    @Test fun aSingleRiseIsLabeledAndTheFollowingDatesSunsetStaysOffTheTable() {
        val day = barrow("2026-04-28")
        day.check(SolarEvent.RISE to "04:53")
        val display = AirportSunDisplay(day, day.at("12:00"), localTime = true)
        assertTrue(display.summary.startsWith("Sunrise "))
        assertFalse(display.summary.contains("Sunset"))
        assertTrue(display.notes.contains("No sunset today"))
        assertTrue(display.notes.contains("No civil dawn or dusk today"))
    }

    @Test fun localAndUtcPreferencesKeepTheAirportDateAndIndicateBothUtcRollovers() {
        val ttn = trenton("2026-06-21")
        val now = ttn.at("21:15")
        val local = AirportSunDisplay(ttn, now, true)
        val utc = AirportSunDisplay(ttn, now, false)
        assertEquals(listOf("Local", "UTC"), local.columns.map { it.title })
        assertEquals(listOf("UTC", "Local"), utc.columns.map { it.title })
        assertEquals(local.date, utc.date)
        assertEquals("Sunday, Jun 21, 2026", local.date)
        assertEquals("EDT (UTC−04:00)", local.zone)
        assertEquals(listOf("21:15", "01:15⁺¹"), local.current.times)
        assertEquals(local.current.times.reversed(), utc.current.times)
        assertEquals(listOf("⁺¹ Following day"), utc.notes)
        assertTrue(utc.summary.endsWith("⁺¹ UTC"))
        assertTrue(local.summary.endsWith(" EDT"))
        assertEquals("Night", local.logging.status)
        assertTrue(requireNotNull(local.logging.change).startsWith("Ends Jun 22, "))
        assertEquals("Outside window", local.passenger.status)
        assertTrue(requireNotNull(utc.passenger.change).startsWith("Starts Jun 22, "))
        assertEquals("14 CFR §61.57(b)", local.passenger.rule)
        val guam = times(13.483952, 144.797129, "Pacific/Guam", "2026-12-25")
        val report = AirportSunDisplay(guam, guam.at("06:00"), false)
        assertTrue(report.current.times.first().endsWith("⁻¹"))
        assertEquals(listOf("⁻¹ Previous day"), report.notes)
    }

    @Test fun previewUsesTheOffsetAtTheEventEvenBeforeTheClocksChange() {
        val spring = trenton("2026-03-08")
        val display = AirportSunDisplay(spring, spring.at("00:30"), true)
        assertEquals("EST (UTC−05:00) → EDT (UTC−04:00)", display.zone)
        assertTrue(display.summary.endsWith(" EDT"))
        assertTrue(requireNotNull(display.logging.change).endsWith("EDT"))
        assertTrue(requireNotNull(display.passenger.change).endsWith("EDT"))
    }

    @Test fun missingAirportZoneUsesTheUtcCalendarAndDoesNotSubstituteThePhoneZone() {
        val day = times(59.449944, -146.307241, null, "2026-12-25")
        day.check(
            SolarEvent.SET to "00:47", SolarEvent.DUSK to "01:43",
            SolarEvent.DAWN to "17:48", SolarEvent.RISE to "18:44",
        )
        assertNull(day.zone)
        assertTrue(day.logging(Instant.parse("2026-12-25T10:00:00Z")).active)
        val display = AirportSunDisplay(day, day.at("10:00"), localTime = true)
        assertEquals(listOf("UTC"), display.columns.map { it.title })
        assertTrue(display.zone.contains("unavailable"))
        assertEquals(listOf("10:00"), display.current.times)
        assertTrue(display.events.all { it.times.size == 1 })
    }

    @Test fun missingOrInvalidCoordinatesAreUnavailable() {
        val date = LocalDate.of(2026, 1, 1)
        assertNull(airportSunTimes(null, -74.0, null, date))
        assertNull(airportSunTimes(40.0, null, null, date))
        assertNull(airportSunTimes(Double.NaN, -74.0, null, date))
        assertNull(airportSunTimes(40.0, -181.0, null, date))
    }
}
