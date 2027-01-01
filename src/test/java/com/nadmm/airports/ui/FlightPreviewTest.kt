package com.nadmm.airports.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

class FlightPreviewTest {
    private val eastern = ZoneId.of("America/New_York")
    private val now = Instant.parse("2026-12-20T13:00:00Z")

    @Test fun calendarAllowsTodayAndLaterButDisablesEarlierDaysAndYears() {
        val dates = PreviewDates(LocalDate.parse("2026-12-20"))
        assertFalse(dates.isSelectableDate(Instant.parse("2026-12-19T23:59:59.999Z").toEpochMilli()))
        assertTrue(dates.isSelectableDate(Instant.parse("2026-12-20T00:00:00Z").toEpochMilli()))
        assertTrue(dates.isSelectableDate(Instant.parse("2026-12-21T00:00:00Z").toEpochMilli()))
        assertFalse(dates.isSelectableYear(2025))
        assertTrue(dates.isSelectableYear(2026))
        assertTrue(dates.isSelectableYear(2027))
    }

    @Test fun calendarChangesAtMidnightInThePreviewZone() {
        val newYear = Instant.parse("2027-01-01T00:00:00Z")
        val december31 = Instant.parse("2026-12-31T00:00:00Z").toEpochMilli()
        val utc = PreviewDates(newYear.atZone(ZoneOffset.UTC).toLocalDate())
        val local = PreviewDates(newYear.atZone(eastern).toLocalDate())
        assertFalse(utc.isSelectableYear(2026))
        assertFalse(utc.isSelectableDate(december31))
        assertTrue(local.isSelectableYear(2026))
        assertTrue(local.isSelectableDate(december31))
        assertTrue(local.isSelectableDate(newYear.toEpochMilli()))
    }

    @Test fun compactCalendarKeepsEveryWeekWithDates() {
        fun weeks(month: String, locale: Locale = Locale.US): Int {
            val millis = LocalDate.parse("$month-01").atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            return calendarWeeks(millis, locale)
        }
        assertEquals(4, weeks("2026-02"))
        assertEquals(5, weeks("2026-12"))
        assertEquals(6, weeks("2027-01"))
        assertEquals(5, weeks("2027-01", Locale.UK))
        assertEquals(5, weeks("2024-02"))
    }

    @Test fun presetsUseElapsedHoursAcrossTheLocalClockChange() {
        val before = Instant.parse("2027-03-14T06:30:42Z")
        val two = FlightPreview.after(2, before)
        val six = FlightPreview.after(6, before)
        assertEquals(2, two.presetHours)
        assertEquals(6, six.presetHours)
        assertEquals(Instant.parse("2027-03-14T08:30:00Z"), two.instant)
        assertEquals(Instant.parse("2027-03-14T12:30:00Z"), six.instant)
    }

    @Test fun reselectingAPresetUsesTheNewMinuteAndCustomKeepsItsOwnSelection() {
        val first = FlightPreview.after(2, now)
        val later = FlightPreview.after(2, now.plusSeconds(75))
        assertEquals(first.instant.plusSeconds(60), later.instant)
        assertEquals(2, later.presetHours)

        val sameTime = LocalDateTime.ofInstant(later.instant, ZoneOffset.UTC)
        val custom = requireNotNull(FlightPreview.custom(sameTime, ZoneOffset.UTC, now))
        assertEquals(later.instant, custom.instant)
        assertNull(custom.presetHours)
    }

    @Test fun customTimeUsesTheSelectedLocalDayAndZone() {
        val selected = LocalDateTime.parse("2026-12-31T22:30")
        val local = requireNotNull(FlightPreview.custom(selected, eastern, now))
        assertNull(local.presetHours)
        assertEquals(Instant.parse("2027-01-01T03:30:00Z"), local.instant)
        assertEquals(Instant.parse("2026-12-31T22:30:00Z"),
            FlightPreview.custom(selected, ZoneOffset.UTC, now)?.instant)
    }

    @Test fun customTimeRejectsPastSkippedAndAmbiguousTimes() {
        fun choice(time: String) = FlightPreview.custom(LocalDateTime.parse(time), eastern, now)
        assertNull(choice("2026-12-20T07:59"))
        assertNull(choice("2026-12-20T08:00"))
        assertNull(choice("2027-03-14T02:30"))
        assertNull(choice("2027-11-07T01:30"))
        assertEquals(Instant.parse("2027-03-14T07:00:00Z"), choice("2027-03-14T03:00")?.instant)
    }
}
