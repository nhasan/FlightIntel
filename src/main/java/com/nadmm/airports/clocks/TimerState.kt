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

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/** All timer timestamps are milliseconds on the elapsed realtime clock, including device sleep. */
@Parcelize
internal data class Stopwatch(
    private val startedAt: Long? = null,
    private val pausedMillis: Long? = null,
    val splits: List<Long> = emptyList(),
) : Parcelable {
    val running get() = startedAt != null
    val active get() = running || pausedMillis != null

    fun elapsed(now: Long): Long = startedAt?.let { (now - it).coerceAtLeast(0) } ?: pausedMillis ?: 0L

    fun start(now: Long): Stopwatch =
        if (running) this else copy(startedAt = now - (pausedMillis ?: 0L), pausedMillis = null)

    fun pause(now: Long): Stopwatch =
        if (running) copy(startedAt = null, pausedMillis = elapsed(now)) else this

    fun mark(now: Long): Stopwatch =
        if (running) copy(splits = splits + elapsed(now)) else this

    fun legMillis(index: Int): Long = splits[index] - (splits.getOrNull(index - 1) ?: 0L)

    fun currentLegMillis(now: Long): Long? = splits.lastOrNull()?.let { (elapsed(now) - it).coerceAtLeast(0) }
}

internal enum class CountdownPhase {
    SETTING, RUNNING, PAUSED, FINISHED;

    val needsConfirmation get() = this == RUNNING || this == PAUSED
}

internal fun needsClockExitConfirmation(watch: Stopwatch, phase: CountdownPhase) =
    watch.active || phase.needsConfirmation

/** Preserve partial edits across tab changes. Each field accepts up to two digits, without wrapping. */
@Parcelize
internal data class DurationInput(val minutes: String = "", val seconds: String = "") : Parcelable {
    val valid get() = validField(minutes) && validField(seconds)
    val totalSeconds get() = if (valid) (minutes.toIntOrNull() ?: 0) * 60 + (seconds.toIntOrNull() ?: 0) else 0

    companion object {
        fun validField(value: String) = value.isEmpty() ||
            (value.length <= 2 && value.all { it in '0'..'9' } && value.toInt() < 60)

        fun fromSeconds(value: Int): DurationInput {
            if (value !in 1..3599) return DurationInput()
            return DurationInput((value / 60).toString(), (value % 60).twoDigits())
        }
    }
}

@Parcelize
internal data class Countdown(
    val input: DurationInput = DurationInput(),
    private val deadline: Long? = null,
    private val pausedMillis: Long? = null,
) : Parcelable {
    val durationMillis get() = input.totalSeconds * 1000L
    val active get() = deadline != null || pausedMillis != null

    fun remaining(now: Long): Long = deadline?.let { (it - now).coerceAtLeast(0) } ?: pausedMillis ?: durationMillis

    fun phase(now: Long): CountdownPhase = when {
        pausedMillis != null -> CountdownPhase.PAUSED
        deadline == null -> CountdownPhase.SETTING
        deadline > now -> CountdownPhase.RUNNING
        else -> CountdownPhase.FINISHED
    }

    fun edit(value: DurationInput): Countdown = if (active) this else Countdown(value)

    fun start(now: Long): Countdown =
        if (deadline != null || durationMillis == 0L) this
        else copy(deadline = now + remaining(now), pausedMillis = null)

    fun pause(now: Long): Countdown =
        if (phase(now) == CountdownPhase.RUNNING) copy(deadline = null, pausedMillis = remaining(now)) else this

    fun reset(): Countdown = Countdown(input)

    fun restart(now: Long): Countdown =
        if (phase(now) == CountdownPhase.FINISHED) reset().start(now) else this
}

internal fun Int.twoDigits(): String = toString().padStart(2, '0')

/** Show the last partial tenth of a countdown until its deadline. Elapsed times round down. */
internal fun formatTimer(millis: Long, countdown: Boolean = false): String = buildString {
    val tenths = millis / 100 + if (countdown && millis % 100 != 0L) 1 else 0
    val seconds = tenths / 10
    if (seconds >= 3600) append((seconds / 3600).toString().padStart(2, '0')).append(':')
    append((seconds / 60 % 60).toInt().twoDigits()).append(':')
    append((seconds % 60).toInt().twoDigits()).append('.').append(tenths % 10)
}
