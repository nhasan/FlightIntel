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

import android.app.Application
import android.database.sqlite.SQLiteException
import android.os.Parcelable
import android.os.SystemClock
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseType
import com.nadmm.airports.settings.FlightSettings
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.ui.navigation.DrawerDestination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.parcelize.Parcelize

/** A pending confirmation may belong to Back (null) or a specific drawer destination. */
@Parcelize
internal data class ClockExit(val destination: DrawerDestination?) : Parcelable

private const val LAST_DURATION = "clocks_countdown_seconds"

/** Keep raw edits across pager and layout changes. Save only the duration in the task. */
internal class DurationEditor(input: DurationInput) {
    val minutes = TextFieldState(input.minutes)
    val seconds = TextFieldState(input.seconds)

    var input: DurationInput
        get() = DurationInput(minutes.text.toString(), seconds.text.toString())
        set(value) = Snapshot.withMutableSnapshot {
            // Observers must see both halves of a preset at once.
            minutes.setTextAndPlaceCursorAtEnd(value.minutes)
            seconds.setTextAndPlaceCursorAtEnd(value.seconds)
            minutes.undoState.clearHistory()
            seconds.undoState.clearHistory()
        }
}

/** Save only user actions. Drawing a new tenth never changes either timer's state. */
internal class ClocksViewModel(app: Application, saved: SavedStateHandle) : AndroidViewModel(app) {
    private val preferences = app.flightPreferences
    private val settings = FlightSettings(preferences)
    private val display = MutableStateFlow(ClockPreferences(settings.localTime))
    val clocks = display.asStateFlow()
    private var lookup: Job? = null

    private val watch = saved.getMutableStateFlow("stopwatch", Stopwatch())
    val stopwatch = watch.asStateFlow()
    private val timer = saved.getMutableStateFlow(
        "countdown", Countdown(DurationInput.fromSeconds(preferences.getInt(LAST_DURATION, 0))),
    )
    val countdown = timer.asStateFlow()
    val duration = DurationEditor(timer.value.input)
    private val exit = saved.getMutableStateFlow<ClockExit?>("pendingExit", null)
    val pendingExit = exit.asStateFlow()

    private val reset = MutableStateFlow<Stopwatch?>(null)
    val undo = reset.asStateFlow()

    init {
        viewModelScope.launch {
            snapshotFlow { duration.input }.collect(::saveDuration)
        }
    }

    fun refreshPreferences() {
        lookup?.cancel()
        val code = settings.homeAirport
        display.value = ClockPreferences(settings.localTime, display.value.home?.takeIf { it.code == code })
        if (code.isBlank() || code == "TEST") return
        lookup = viewModelScope.launch {
            val home = withContext(Dispatchers.IO) { loadHomeZone(code) }
            display.value = display.value.copy(home = home)
        }
    }

    fun leave() {
        saveDuration(duration.input)
        lookup?.cancel()
        reset.value = null
    }

    private fun loadHomeZone(code: String): HomeZone? {
        return try {
            // Only the home clock needs airport data. Recheck after an installation or repair.
            val db = DatabaseManager.instance(getApplication()).catalogDatabase(DatabaseType.AIRPORTS)?.first
                ?: return null
            db.query(
                Airports.TABLE_NAME, arrayOf(Airports.TIMEZONE_ID),
                "${Airports.ICAO_CODE} = ? OR ${Airports.FAA_CODE} = ?", arrayOf(code, code),
                null, null, null, "1",
            ).use { cursor -> if (cursor.moveToFirst()) homeZone(code, cursor.getString(0)) else null }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: SQLiteException) {
            null
        } catch (_: IllegalStateException) {
            null // A database can close during replacement.
        } catch (_: SecurityException) {
            null
        }
    }

    fun startStopwatch() {
        watch.value = watch.value.start(SystemClock.elapsedRealtime())
        reset.value = null
    }

    fun markLeg() {
        watch.value = watch.value.mark(SystemClock.elapsedRealtime())
    }

    fun pauseStopwatch() {
        watch.value = watch.value.pause(SystemClock.elapsedRealtime())
    }

    fun resetStopwatch() {
        val previous = watch.value
        if (previous.running || !previous.active) return
        reset.value = previous.takeIf { it.splits.isNotEmpty() }
        watch.value = Stopwatch()
    }

    fun finishUndo(restore: Boolean) {
        if (restore && !watch.value.active) reset.value?.let { watch.value = it }
        reset.value = null
    }

    fun editCountdown(input: DurationInput) {
        if (timer.value.active) return
        duration.input = input
        saveDuration(input)
    }

    private fun saveDuration(input: DurationInput) {
        if (timer.value.active || timer.value.input == input) return
        timer.value = timer.value.edit(input)
        if (input.valid) preferences.edit { putInt(LAST_DURATION, input.totalSeconds) }
    }

    fun startCountdown() {
        val now = SystemClock.elapsedRealtime()
        // Start can be tapped before the observer has received the last keystroke.
        saveDuration(duration.input)
        timer.value = timer.value.start(now)
    }

    fun pauseCountdown() {
        timer.value = timer.value.pause(SystemClock.elapsedRealtime())
    }

    fun restartCountdown() {
        timer.value = timer.value.restart(SystemClock.elapsedRealtime())
    }

    fun resetCountdown() {
        if (timer.value.phase(SystemClock.elapsedRealtime()) != CountdownPhase.RUNNING) {
            timer.value = timer.value.reset()
            duration.input = timer.value.input
        }
    }

    fun confirmExit(destination: DrawerDestination?): Boolean {
        if (exit.value != null) return true
        if (!needsClockExitConfirmation(watch.value, timer.value.phase(SystemClock.elapsedRealtime()))) return false
        exit.value = ClockExit(destination)
        return true
    }

    fun takeExit(): ClockExit? = exit.value?.also { exit.value = null }

    fun cancelExit() {
        exit.value = null
    }
}
