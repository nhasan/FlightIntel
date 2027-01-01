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

package com.nadmm.airports.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.isInputValid
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.time.Duration.Companion.days

/** Update on return to a live screen, then at each minute boundary. */
internal val flightTimeTicks = flow {
    while (true) {
        val now = System.currentTimeMillis()
        emit(now)
        delay(60_000 - now % 60_000)
    }
}

@Composable
internal fun liveTimeMillis() = flightTimeTicks.collectAsStateWithLifecycle(System.currentTimeMillis()).value

/** A preset captures an instant once, even when the live clock or the feed changes. */
internal data class FlightPreview(val instant: Instant, val presetHours: Int? = null) : Serializable {
    companion object {
        // Match the minute displayed by the picker and the countdowns.
        fun after(hours: Int, now: Instant = Instant.now()) =
            FlightPreview(now.truncatedTo(ChronoUnit.MINUTES).plus(hours.toLong(), ChronoUnit.HOURS), hours)

        /** A local clock time can be skipped or occur twice at a daylight saving change. */
        fun custom(time: LocalDateTime, zone: ZoneId, now: Instant = Instant.now()): FlightPreview? {
            val offset = zone.rules.getValidOffsets(time).singleOrNull() ?: return null
            return time.toInstant(offset).takeIf { it > now }?.let { FlightPreview(it) }
        }
    }
}

/** Keep the picker above adaptive filter rows so a rotation preserves an unfinished selection. */
@Composable
internal fun FlightTimeChips(
    preview: FlightPreview?,
    zone: ZoneId?,
    customLabel: (Instant) -> String = { "Custom" },
    layout: @Composable (chips: @Composable () -> Unit) -> Unit = { it() },
    select: (FlightPreview?) -> Unit,
) {
    var picker by rememberSaveable { mutableStateOf(false) }
    layout {
        FlightIntelChoiceChipRow {
            FlightIntelChoiceChip("Now", preview == null) { select(null) }
            for (hours in listOf(2, 6)) {
                FlightIntelChoiceChip(
                    "+${hours}h", preview?.presetHours == hours,
                    reselectLabel = "Preview $hours hours from now",
                ) { select(FlightPreview.after(hours)) }
            }
            val custom = preview?.takeIf { it.presetHours == null }
            FlightIntelChoiceChip(
                custom?.instant?.let(customLabel) ?: "Custom", custom != null,
                reselectLabel = "Edit preview date and time",
            ) { picker = true }
        }
    }
    if (picker) FlightPicker(preview?.instant ?: Instant.now(), zone ?: ZoneId.of("UTC"), { picker = false }) {
        picker = false
        select(it)
    }
}

private val previewDay = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)
private val dayMillis = 1.days.inWholeMilliseconds

/** Material dates encode the calendar day as midnight UTC, even for a local preview. */
private fun calendarDay(millis: Long) = LocalDate.ofEpochDay(millis / dayMillis)

internal data class PreviewDates(private val today: LocalDate) : SelectableDates {
    private val firstDayMillis = today.toEpochDay() * dayMillis

    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= firstDayMillis
    override fun isSelectableYear(year: Int) = year >= today.year
}

internal fun calendarWeeks(monthMillis: Long, locale: Locale): Int {
    val first = calendarDay(monthMillis).withDayOfMonth(1)
    val leadingDays = first[WeekFields.of(locale).dayOfWeek()] - 1
    return (leadingDays + first.lengthOfMonth() + 6) / 7
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FlightPicker(at: Instant, zone: ZoneId, dismiss: () -> Unit, select: (FlightPreview) -> Unit) {
    val now = Instant.ofEpochMilli(liveTimeMillis())
    val today = now.atZone(zone).toLocalDate()
    val local = maxOf(at, now).atZone(zone)
    val date = rememberDatePickerState(
        initialSelectedDateMillis = local.toLocalDate().toEpochDay() * dayMillis,
        selectableDates = remember(today) { PreviewDates(today) },
    )
    val time = rememberTimePickerState(local.hour, local.minute, is24Hour = true)
    val day = date.selectedDateMillis?.let(::calendarDay)
    val chosen = if (time.isInputValid) day?.atTime(time.hour, time.minute) else null
    val valid = chosen != null && FlightPreview.custom(chosen, zone, now) != null
    val wide = LocalWindowInfo.current.containerDpSize.width >= 640.dp
    // Material keeps incomplete dates in the field itself. Move that field with its saved edits.
    val calendar = remember(date) {
        movableContentOf<Modifier> { modifier -> FlightCalendar(date, modifier) }
    }

    BasicAlertDialog(
        onDismissRequest = dismiss,
        modifier = Modifier.safeDrawingPadding().width(if (wide) 648.dp else 360.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(shape = AlertDialogDefaults.shape, color = AlertDialogDefaults.containerColor) {
            BoxWithConstraints {
                // A landscape keyboard can leave only enough height for one row of fields.
                val short = wide && maxHeight < 228.dp
                val typedDate = date.displayMode == DisplayMode.Input
                val summary = listOfNotNull(day?.format(previewDay), zone.id).joinToString(" · ")
                val actions = @Composable {
                    Row(
                        if (short) Modifier else Modifier.padding(end = 12.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(onClick = dismiss) { Text("Cancel") }
                        TextButton(enabled = valid, onClick = {
                            if (chosen != null) FlightPreview.custom(chosen, zone)?.let(select)
                        }) { Text("Preview") }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (wide && (!short || typedDate)) {
                        calendar(if (short) Modifier.weight(1f) else Modifier.width(360.dp))
                    }
                    Column(
                        if (short && typedDate) Modifier.width(224.dp) else Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (!short) {
                            PreviewHeading(date, summary)
                            if (!wide) calendar(Modifier.weight(1f, fill = false))
                            // Match the Material calendar grid's horizontal padding.
                            HorizontalDivider(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp))
                        }
                        CompactTimeInput(time)
                        if (!short && chosen != null && !valid) {
                            Text(
                                if (zone.rules.getValidOffsets(chosen).size == 1) "Choose a future date and time."
                                else "Choose another time outside the clock change.",
                                Modifier.padding(horizontal = 12.dp),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (!short) Row(Modifier.align(Alignment.End)) { actions() }
                    }
                    if (short) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(summary, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
                            actions()
                        }
                    }
                }
                // TimeInput requests focus on entry. Let the user see the calendar before typing.
                val focus = LocalFocusManager.current
                LaunchedEffect(Unit) { focus.clearFocus() }
            }
        }
    }
}

@Composable
private fun CompactTimeInput(time: TimePickerState) {
    // Material 3 fixes the fields at 96 × 72 dp. Scope the reduction to TimeInput
    // so the calendar and dialog controls keep their usual sizes.
    val scale = 0.75f
    val screen = LocalDensity.current
    val compact = remember(screen) { Density(screen.density * scale, screen.fontScale) }
    val type = MaterialTheme.typography
    val label = type.bodySmall
    val typography = type.copy(
        displayMedium = type.displaySmall,
        // Keep hour, minute and validation labels at their original size.
        bodySmall = label.copy(fontSize = label.fontSize / scale, lineHeight = label.lineHeight / scale),
    )
    CompositionLocalProvider(LocalDensity provides compact) {
        MaterialTheme(typography = typography) { TimeInput(time) }
    }
}

@Composable
private fun PreviewHeading(date: DatePickerState, summary: String) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Select preview time", style = MaterialTheme.typography.titleLarge)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (date.displayMode == DisplayMode.Picker) {
            TooltipIconButton(R.drawable.ic_outline_edit_24, "Enter date") {
                date.displayMode = DisplayMode.Input
            }
        } else {
            TextButton(onClick = { date.displayMode = DisplayMode.Picker }) { Text("Calendar") }
        }
    }
}

@Composable
private fun FlightCalendar(date: DatePickerState, modifier: Modifier) {
    // The stock grid reserves six weeks. Limit the viewport to populated rows and
    // keep the whole picker scrollable for the year grid, large fonts and the IME.
    val viewport = if (date.displayMode == DisplayMode.Picker) {
        val weeks = calendarWeeks(date.displayedMonthMillis, date.locale)
        modifier.heightIn(max = 56.dp + 48.dp * (weeks + 1))
    } else modifier
    // Material remembers the typed-date validator. Refresh it when the preview zone crosses midnight.
    key(date.selectableDates) {
        DatePicker(
            state = date,
            modifier = viewport.verticalScroll(rememberScrollState()),
            title = null,
            headline = null,
            showModeToggle = false,
        )
    }
}
