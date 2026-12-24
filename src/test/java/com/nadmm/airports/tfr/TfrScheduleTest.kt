package com.nadmm.airports.tfr

import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.hours

class TfrScheduleTest {
    private fun utc(timestamp: String) = Instant.parse(timestamp + ":00Z").toEpochMilli()

    private fun shape(
        start: Long? = null, end: Long? = null, from: Long? = null, to: Long? = null,
    ) = TfrShape(DoubleArray(0), DoubleArray(0), activeTime = start, expireTime = end,
        dailyStart = from, dailyEnd = to)

    private fun carmel() = Tfr().apply {
        activeTime = utc("2026-11-26T20:30")
        expireTime = utc("2026-12-25T02:00")
        text = "(2100 LOCAL 12/24/26) DLY 2030-0200 (1530-2100 LOCAL)."
        shapes += shape(activeTime, expireTime, activeTime, expireTime)
    }

    @Test fun overnightScheduleUsesUtcClocksEvenWhenTheFeedSpansAMonth() {
        val tfr = carmel()
        val from = utc("2026-12-19T20:30")
        val to = utc("2026-12-20T02:00")
        assertEquals("Starts in <1 min", tfr.countdown(from - 1))
        assertEquals(TfrTiming(TfrStatus.ACTIVE, from, to), tfr.timingAt(from))
        assertEquals("Ends in 5 h 30 min", tfr.countdown(from))
        assertEquals("Ends in 2 h", tfr.countdown(utc("2026-12-20T00:00")))
        assertEquals(TfrStatus.ACTIVE, tfr.statusAt(to - 1))
        assertEquals("Starts in 18 h 30 min", tfr.countdown(to))
        assertEquals(TfrStatus.EXPIRED, tfr.statusAt(tfr.expireTime))
        assertNull(tfr.countdown(tfr.expireTime))
        assertEquals(TfrStatus.UPCOMING, tfr.statusAt(tfr.activeTime - 1))
    }

    @Test fun daylightAndLocalDatesFollowTheOccurrence() {
        val schedule = carmel().schedules().single()
        val now = utc("2026-12-20T01:00")
        assertEquals("Daily 20:30–02:00 UTC (+1 day)", schedule.label(now, ZoneOffset.UTC))
        assertEquals("Daily 15:30–21:00 EST", schedule.label(now, ZoneId.of("America/New_York")))
    }

    @Test fun localClockChangeLeavesTheUtcDurationIntact() {
        val from = utc("2027-03-14T06:30")
        val schedule = Tfr().apply { text = "DLY 0630-0830" }
            .schedule(shape(from = from, to = from + 2.hours.inWholeMilliseconds))
        assertEquals("Daily 01:30 EST–04:30 EDT", schedule.label(from, ZoneId.of("America/New_York")))
        assertEquals("Ends in 2 h", schedule.at(from).countdown(from))
    }

    @Test fun weekdayOnlyScheduleSkipsSundayAndMondayAndStopsAfterTheLastSaturday() {
        val tfr = Tfr().apply {
            activeTime = utc("2026-11-01T11:00")
            expireTime = utc("2027-03-14T13:00")
            shapes += shape(activeTime, expireTime, activeTime, expireTime)
            text = "DEADLY FORCE. (0400 LOCAL 03/14/27) TUE, THU, SAT 1100-1300 (0200-0400 LOCAL)."
        }
        val saturday = utc("2026-12-19T11:00")
        val end = utc("2026-12-19T13:00")
        val tuesday = utc("2026-12-22T11:00")
        assertEquals(TfrTiming(TfrStatus.ACTIVE, saturday, end), tfr.timingAt(saturday))
        assertEquals(tuesday, tfr.timingAt(end).start)
        assertEquals(TfrStatus.UPCOMING, tfr.statusAt(utc("2026-12-20T12:00")))
        assertEquals(TfrStatus.EXPIRED, tfr.statusAt(utc("2027-03-13T13:00")))
        assertEquals("Tue, Thu, Sat 11:00–13:00 UTC", tfr.schedules().single().label(end, ZoneOffset.UTC))
    }

    @Test fun beforeMidnightInLocalTimeShiftsTheWeekdayToo() {
        val from = utc("2026-12-15T01:00")
        val tfr = Tfr().apply { text = "TUE 0100-0300" }
        val schedule = tfr.schedule(shape(from = from, to = from + 2.hours.inWholeMilliseconds))
        assertEquals("Mon 20:00–22:00 EST", schedule.label(from, ZoneId.of("America/New_York")))
        assertEquals(utc("2026-12-22T01:00"), schedule.at(utc("2026-12-15T03:00")).start)
    }

    @Test fun overnightWeekdayBelongsToTheDayOnWhichItStarts() {
        val from = utc("2026-12-19T20:30")
        val tfr = Tfr().apply {
            text = "SAT 2030-0200"
            shapes += shape(from = from, to = utc("2026-12-19T02:00"))
        }
        assertEquals(TfrStatus.ACTIVE, tfr.statusAt(utc("2026-12-20T01:00")))
        assertEquals(utc("2026-12-26T20:30"), tfr.timingAt(utc("2026-12-20T02:00")).start)
    }

    @Test fun partialOrUnrecognizedWindowsDoNotClaimContinuousActivity() {
        val tfr = carmel()
        val now = utc("2026-12-19T21:00")
        for (notice in listOf(null, "DEADLY 2030-0200", "MON-FRI 2030-0200",
            "DLY 2030-0100", "THU 2030-0200\nSAT 2030-0200", "DLY 2030-0200\nDLY 0400-0500")) {
            tfr.text = notice
            assertEquals(TfrStatus.CHECK, tfr.statusAt(now))
            assertNull(tfr.countdown(now))
        }
        assertEquals(TfrStatus.CHECK, tfr.schedule(shape(from = now)).at(now).status)
        assertEquals(TfrStatus.CHECK, tfr.schedule(shape(to = now)).at(now).status)
        assertEquals(TfrStatus.EXPIRED, tfr.statusAt(tfr.expireTime))
    }

    @Test fun uncertainAreaDoesNotHideAKnownActiveAreaOrGiveAFalseEnd() {
        val tfr = Tfr().apply {
            shapes += shape(from = 100)
            shapes += shape(50, 150)
        }
        assertEquals(TfrStatus.ACTIVE, tfr.statusAt(100))
        assertNull(tfr.countdown(100))
        assertEquals(TfrStatus.CHECK, tfr.statusAt(150))
    }

    @Test fun overlappingAndAdjoiningAreasKeepOneContinuousCountdownUntilTheFirstGap() {
        val tfr = Tfr().apply {
            activeTime = 10
            expireTime = 120
            shapes += shape(0, 40)
            shapes += shape(20, 50)
            shapes += shape(50, 80)
            shapes += shape(90, 160)
        }
        assertEquals(TfrTiming(TfrStatus.ACTIVE, 10, 80), tfr.timingAt(10))
        assertEquals(TfrTiming(TfrStatus.UPCOMING, 90, 120), tfr.timingAt(80))
        assertEquals(TfrTiming(TfrStatus.ACTIVE, 90, 120), tfr.timingAt(119))
        assertEquals(TfrStatus.EXPIRED, tfr.statusAt(120))
    }

    @Test fun adjoiningAreasCanExtendAnActiveNoticePastTheCountdownLimit() {
        val now = utc("2026-12-19T12:00")
        val first = TfrSchedule(now, utc("2026-12-21T23:00"))
        val second = TfrSchedule(first.end, utc("2026-12-29T12:00"))
        val areas = listOf(first, second)
        assertEquals("Ends in 2 d 11 h", first.at(now).countdown(now))
        assertNull(areas.timingAt(now).countdown(now))
        assertEquals("Ends in 9 d", areas.timingAt(now + 1).countdown(now + 1))
    }

    @Test fun aContinuousAreaCanKeepAnIntermittentNoticeActive() {
        val tfr = carmel()
        val now = utc("2026-12-19T15:00")
        val daily = tfr.shapes.single()
        tfr.shapes += shape()
        assertEquals(TfrStatus.ACTIVE, tfr.statusAt(now))
        assertEquals(tfr.expireTime, tfr.timingAt(now).end)
        assertEquals(TfrStatus.UPCOMING, tfr.schedule(daily).at(now).status)
    }

    @Test fun dailyWindowIsClippedToParentStartAndEnd() {
        val tfr = carmel().apply {
            activeTime = utc("2026-12-19T22:00")
            expireTime = utc("2026-12-20T00:30")
        }
        assertEquals(tfr.activeTime, tfr.timingAt(tfr.activeTime - 1).start)
        assertEquals(tfr.expireTime, tfr.timingAt(tfr.activeTime).end)
        assertEquals(TfrStatus.EXPIRED, tfr.statusAt(tfr.expireTime))
    }

    @Test fun equalClockTimesAcrossDaysWithDailyServiceCoverTheWholePeriod() {
        val from = utc("2026-12-19T12:00")
        val end = utc("2026-12-22T12:00")
        val schedule = Tfr().apply { text = "DLY 1200-1200" }.schedule(shape(from, end, from, end))
        assertNull(schedule.label(from, ZoneOffset.UTC))
        assertEquals(TfrTiming(TfrStatus.ACTIVE, from, end), schedule.at(from))
    }

    @Test fun consecutiveTwentyFourHourWindowsEndAfterTheLastSelectedWeekday() {
        val from = utc("2026-12-18T12:00")
        val end = utc("2026-12-29T12:00")
        val schedule = Tfr().apply { text = "FRI, SAT 1200-1200" }.schedule(shape(from, end, from, end))
        assertEquals(utc("2026-12-20T12:00"), schedule.at(from).end)
        assertEquals(utc("2026-12-25T12:00"), schedule.at(utc("2026-12-20T12:00")).start)
    }
}
