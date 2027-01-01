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

package com.nadmm.airports.clocks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerStateTest {
    @Test fun legsAndPauseUseTapTimesBetweenDisplayUpdates() {
        val first = Stopwatch().start(1_000).mark(1_159)
        assertEquals(159L, first.legMillis(0))
        assertEquals(0L, first.currentLegMillis(1_159))
        val paused = first.mark(1_207).pause(1_232)
        assertFalse(paused.running)
        assertTrue(paused.active)
        assertEquals(listOf(159L, 207L), paused.splits)
        assertEquals(48L, paused.legMillis(1))
        assertEquals(25L, paused.currentLegMillis(50_000))
        assertEquals(232L, paused.elapsed(50_000))
        assertEquals(paused, paused.mark(50_001).pause(50_002))

        val resumed = paused.start(60_000).mark(60_120)
        assertEquals(352L, resumed.splits.last())
        assertEquals(145L, resumed.legMillis(2))
        assertEquals(12L, resumed.currentLegMillis(60_132))
        assertEquals(listOf(159L, 207L), paused.splits)
    }

    @Test fun stopwatchHandlesImmediatePauseAndDuplicateStart() {
        val ready = Stopwatch()
        assertFalse(ready.active)
        assertNull(ready.currentLegMillis(10))
        assertEquals(ready, ready.pause(10).mark(10))
        val paused = ready.start(10).pause(10)
        assertTrue(paused.active)
        assertEquals(0L, paused.elapsed(100))
        assertEquals(23L, paused.start(100).start(110).elapsed(123))
    }

    @Test fun timersAdvanceIndependentlyWithoutDisplayTicks() {
        val stopwatch = Stopwatch().start(5_000)
        val countdown = Countdown(DurationInput.fromSeconds(90)).start(6_000)
        val paused = stopwatch.pause(7_000)
        assertEquals(CountdownPhase.RUNNING, countdown.phase(95_999))
        assertEquals(1L, countdown.remaining(95_999))
        assertEquals(CountdownPhase.FINISHED, countdown.phase(96_000))
        assertEquals(0L, countdown.remaining(9_000_000))
        assertEquals(2_000L, paused.elapsed(9_000_000))
        assertEquals(8_995_000L, stopwatch.elapsed(9_000_000))
    }

    @Test fun choosingAPresetAfterAManualEditSetsTheDurationWithoutStarting() {
        val preset = DurationInput.fromSeconds(90)
        val manual = Countdown(preset).edit(DurationInput("1", "31"))
        assertEquals(91, manual.input.totalSeconds)
        val selected = manual.edit(preset)
        assertEquals(CountdownPhase.SETTING, selected.phase(1_000))
        assertEquals(90_000L, selected.remaining(120_000))
        assertEquals(preset, selected.start(120_000).pause(121_000).reset().input)
    }

    @Test fun countdownPausesPreciselyAndResumesOnlyRemainingTime() {
        val setting = Countdown(DurationInput("1", "30"))
        val running = setting.start(500)
        assertEquals(running, running.start(502).edit(DurationInput()))
        val paused = running.pause(1_477)
        assertEquals(89_023L, paused.remaining(2_000_000))
        assertEquals(CountdownPhase.PAUSED, paused.phase(2_000_000))
        assertEquals(paused, paused.pause(2_000_000))
        val resumed = paused.start(2_000_000)
        assertEquals(1L, resumed.remaining(2_089_022))
        assertEquals(CountdownPhase.FINISHED, resumed.phase(2_089_023))
        assertEquals(setting, paused.reset())
        assertEquals(setting, resumed.reset())
        assertEquals(90_000L, resumed.restart(3_000_000).remaining(3_000_000))
    }

    @Test fun expiryCannotBePausedOrResumedByLateActions() {
        val setting = Countdown(DurationInput(seconds = "1"))
        val countdown = setting.start(2_000)
        assertFalse(setting.phase(2_000).needsConfirmation)
        assertTrue(countdown.phase(2_999).needsConfirmation)
        assertTrue(countdown.pause(2_999).phase(10_000).needsConfirmation)
        assertFalse(countdown.phase(3_000).needsConfirmation)
        assertTrue(countdown.active)
        assertEquals(countdown, countdown.pause(3_000).start(3_001))
        assertEquals(CountdownPhase.FINISHED, countdown.phase(3_002))
        assertEquals(1_000L, countdown.restart(3_002).remaining(3_002))
        assertFalse(countdown.reset().active)
    }

    @Test fun exitProtectsEitherTimerIncludingAPausedWatchAfterTheCountdownFinishes() {
        val watch = Stopwatch().start(150).mark(350)
        val timer = Countdown(DurationInput(seconds = "3")).start(1_000)
        val paused = timer.pause(3_900)
        val afterVisit = 90_000L
        assertFalse(needsClockExitConfirmation(Stopwatch(), CountdownPhase.SETTING))
        assertTrue(needsClockExitConfirmation(Stopwatch(), timer.phase(3_999)))
        assertTrue(needsClockExitConfirmation(Stopwatch(), paused.phase(afterVisit)))
        assertFalse(needsClockExitConfirmation(Stopwatch(), timer.phase(afterVisit)))
        for (phase in CountdownPhase.entries) {
            assertTrue(needsClockExitConfirmation(watch, phase))
            assertTrue(needsClockExitConfirmation(watch.pause(600), phase))
        }
    }

    @Test fun exitMessageReflectsWhichTimersWillBeLostAsTheCountdownExpires() {
        val pausedWatch = Stopwatch().start(100).mark(200).pause(300)
        val countdown = Countdown(DurationInput(seconds = "3")).start(1_000)
        assertEquals(
            "The countdown will stop. Your set duration will be kept.",
            clockExitMessage(Stopwatch(), countdown.pause(2_000).phase(4_000)),
        )
        assertEquals(
            "Both timers will stop and the stopwatch history will be cleared.",
            clockExitMessage(pausedWatch, countdown.phase(3_999)),
        )
        assertEquals(
            "The stopwatch time and any recorded legs will be cleared.",
            clockExitMessage(pausedWatch, countdown.phase(4_000)),
        )
    }

    @Test fun numericInputDoesNotWrapOrStartWhenEmptyOrInvalid() {
        for (bad in listOf("-1", "60", "99", "100", "000", "0a", "5.0")) {
            assertFalse(DurationInput(minutes = bad).valid)
            val timer = Countdown(DurationInput("01", bad)).start(0)
            assertFalse(timer.active)
        }
        assertFalse(Countdown().start(0).active)
        assertFalse(Countdown(DurationInput("00", "0")).start(0).active)
        assertEquals(60, DurationInput(minutes = "1").totalSeconds)
        assertEquals(3, DurationInput(seconds = "03").totalSeconds)
        assertEquals(3599, DurationInput("59", "59").totalSeconds)
        for (seconds in listOf(0, 1, 60, 90, 120, 180, 300, 3599)) {
            assertEquals(seconds, DurationInput.fromSeconds(seconds).totalSeconds)
        }
        assertEquals(DurationInput(), DurationInput.fromSeconds(3600))
        assertEquals(DurationInput(), DurationInput.fromSeconds(-1))
    }

    @Test fun countdownReachesZeroOnlyAtDeadlineAndStopwatchShowsHours() {
        assertEquals("00:00.0", formatTimer(0, countdown = true))
        assertEquals("00:00.1", formatTimer(1, countdown = true))
        assertEquals("00:00.1", formatTimer(100, countdown = true))
        assertEquals("00:00.2", formatTimer(101, countdown = true))
        assertEquals("01:00.0", formatTimer(59_999, countdown = true))
        assertEquals("00:59.9", formatTimer(59_999))
        assertEquals("59:59.9", formatTimer(3_599_999))
        assertEquals("01:00:00.0", formatTimer(3_600_000))
        assertEquals("100:00:00.1", formatTimer(360_000_100))
    }
}
