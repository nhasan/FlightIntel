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

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.text.input.then
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LongState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.ChoiceChipHorizontalPadding
import com.nadmm.airports.ui.FlightIntelChoiceChip
import com.nadmm.airports.ui.SelectAllOnFocus
import java.time.Instant
import java.time.ZoneId

private val presets = listOf(60, 90, 120, 180, 300)

private fun durationLabel(seconds: Int) = "${seconds / 60}:${(seconds % 60).twoDigits()}"

@Composable
internal fun CountdownScreen(
    timer: Countdown, phase: CountdownPhase, now: LongState, localFirst: Boolean, model: ClocksViewModel,
) {
    val focus = LocalFocusManager.current
    val face: @Composable () -> Unit = {
        if (phase == CountdownPhase.SETTING) {
            DurationFields(model.duration)
        } else {
            CountdownFace(timer, phase, now)
        }
    }
    val controls: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val input = model.duration.input
            if (phase == CountdownPhase.SETTING) {
                Presets(input.totalSeconds) { seconds ->
                    focus.clearFocus()
                    model.editCountdown(DurationInput.fromSeconds(seconds))
                }
            } else {
                CountdownDetails(timer, phase, now, localFirst)
            }
            when (phase) {
                CountdownPhase.SETTING -> TimerActions(
                    stringResource(R.string.start),
                    onPrimary = {
                        focus.clearFocus()
                        model.startCountdown()
                    },
                    enabled = input.totalSeconds > 0,
                    secondary = "Clear",
                    secondaryEnabled = !input.valid || input.totalSeconds > 0,
                    onSecondary = {
                        focus.clearFocus()
                        model.editCountdown(DurationInput())
                    },
                )
                CountdownPhase.RUNNING -> TimerActions(stringResource(R.string.pause), model::pauseCountdown)
                CountdownPhase.PAUSED -> TimerActions(
                    stringResource(R.string.resume), model::startCountdown,
                    secondary = stringResource(R.string.reset), onSecondary = model::resetCountdown,
                )
                CountdownPhase.FINISHED -> TimerActions(
                    stringResource(R.string.restart), model::restartCountdown,
                    secondary = stringResource(R.string.reset), onSecondary = model::resetCountdown,
                )
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        val wide = maxWidth >= 568.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val scroll = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)
        if (wide) {
            Row(Modifier.fillMaxSize().then(scroll), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f)) { face() }
                Column(Modifier.weight(1f)) { controls() }
            }
        } else {
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 540.dp).fillMaxSize().then(scroll),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                face()
                controls()
            }
        }
    }
}

@Composable
private fun Presets(selected: Int, select: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 8.dp
        val measurer = rememberTextMeasurer()
        val label = measurer.measure("0:00", MaterialTheme.typography.labelLarge)
        val chip = with(LocalDensity.current) { label.size.width.toDp() } + ChoiceChipHorizontalPadding * 2
        // Wrap three and two instead of leaving one preset by itself.
        val perRow = if ((chip + gap) * presets.size - gap <= maxWidth) presets.size else 3
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            maxItemsInEachRow = perRow,
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
        ) {
            for (seconds in presets) {
                FlightIntelChoiceChip(durationLabel(seconds), selected == seconds) { select(seconds) }
            }
        }
    }
}

@Composable
private fun DurationFields(editor: DurationEditor) {
    ClockCard(Modifier.fillMaxWidth()) {
        Text("Set duration", style = MaterialTheme.typography.titleMedium)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DurationField(Modifier.weight(1f), "Minutes", editor.minutes, ImeAction.Next)
            Text(":", style = MaterialTheme.typography.headlineLarge)
            DurationField(Modifier.weight(1f), "Seconds", editor.seconds, ImeAction.Done)
        }
        if (!editor.input.valid) {
            Text(
                "Enter 00 to 59 for each field.", color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

// Keep 60–99 editable so the field can explain the range error.
internal val DurationDigits = InputTransformation.maxLengthReject(2).then {
    if (asCharSequence().any { it !in '0'..'9' }) revertAllChanges()
}

internal val DurationPadding = OutputTransformation {
    if (length < 2) insert(0, "0".repeat(2 - length))
}

@Composable
private fun DurationField(modifier: Modifier, label: String, field: TextFieldState, ime: ImeAction) {
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    SelectAllOnFocus(field, focused)
    OutlinedTextField(
        state = field,
        modifier = modifier.onFocusChanged { focused = it.isFocused },
        label = { Text(label) },
        textStyle = MaterialTheme.typography.displaySmall.copy(textAlign = TextAlign.Center, fontFeatureSettings = "tnum"),
        inputTransformation = DurationDigits,
        outputTransformation = if (focused) null else DurationPadding,
        lineLimits = TextFieldLineLimits.SingleLine,
        isError = !DurationInput.validField(field.text.toString()),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ime),
        onKeyboardAction = if (ime == ImeAction.Done) KeyboardActionHandler { focus.clearFocus() } else null,
    )
}

@Composable
private fun CountdownFace(timer: Countdown, phase: CountdownPhase, now: LongState) {
    val finished = phase == CountdownPhase.FINISHED
    val remaining = timer.remaining(now.longValue)
    ClockCard(Modifier.fillMaxWidth()) {
        Text(
            when (phase) {
                CountdownPhase.RUNNING -> "Running"
                CountdownPhase.PAUSED -> "Paused"
                else -> "Time up"
            },
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = if (finished) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        ClockDigits(formatTimer(remaining, countdown = true), timer = true, finished = finished)
        LinearProgressIndicator(
            progress = { remaining.toFloat() / timer.durationMillis },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            drawStopIndicator = {},
        )
    }
}

@Composable
private fun CountdownDetails(timer: Countdown, phase: CountdownPhase, now: LongState, localFirst: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TimerDetail("Duration", durationLabel(timer.input.totalSeconds))
        if (phase == CountdownPhase.RUNNING) {
            // A wall clock adjustment changes the projected end, never the timer itself.
            val second by remember(now) { derivedStateOf { now.longValue / 1000 } }
            val end = remember(timer, second, localFirst) {
                val target = Instant.now().plusMillis(timer.remaining(SystemClock.elapsedRealtime()))
                endTime(target, localFirst, ZoneId.systemDefault())
            }
            TimerDetail("Ends at", end)
        }
    }
}

@Composable
private fun TimerDetail(label: String, value: String) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
    }
}
