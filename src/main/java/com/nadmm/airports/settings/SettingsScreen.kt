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

package com.nadmm.airports.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportIdentifier
import com.nadmm.airports.afd.AirportName
import com.nadmm.airports.afd.AirportPicker
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.ToolbarNavigationIcon
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.screenLayout
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun HomeAirportPicker(back: () -> Unit, choose: (String) -> Unit) {
    AirportPicker("Choose home airport", back = back, onTest = { choose("TEST") }) { choose(it.code) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(model: SettingsViewModel, back: () -> Unit, chooseHome: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()
    val behavior = TopAppBarDefaults.pinnedScrollBehavior()
    val feedback = rememberFeedback()
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(model, owner, feedback) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            model.homeChanges.collect { edit ->
                val message = if (edit.selected.isEmpty()) "Home airport cleared" else "Home airport set to ${edit.selected}"
                feedback.offer(message, "Undo", edit) { model.undoHome(edit) }
            }
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    ToolbarNavigationIcon(onClick = back)
                },
                scrollBehavior = behavior,
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        snackbarHost = { FeedbackHost(feedback) },
    ) { padding ->
        val values = state.values
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            val wide = screenLayout.fitsTwoColumns(maxWidth)
            val spacing = Arrangement.spacedBy(14.dp)
            val personal: @Composable () -> Unit = {
                HomeAirport(state, chooseHome, model::setHome)
                Startup(values, model::change)
                DisplayTime(values.localTime) { model.change { localTime = it } }
            }
            val resources: @Composable () -> Unit = {
                Location(values, model::change)
                SettingsGroup("Data usage") {
                    ToggleSetting(
                        "Use mobile data", values.mobileData,
                        "Allow weather updates, charts and books on metered networks. Database downloads always ask.",
                    ) { model.change { mobileData = it } }
                }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = spacing,
            ) {
                if (wide) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = spacing) { personal() }
                        Column(Modifier.weight(1f), verticalArrangement = spacing) { resources() }
                    }
                } else {
                    personal()
                    resources()
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth(), colors = facilityCardColors(), content = content)
    }
}

@Composable
private fun HomeAirport(state: SettingsState, open: () -> Unit, setHome: (String) -> Unit) {
    val code = state.values.homeAirport
    val airport = state.airport
    val suggestion = state.suggestion
    SettingsGroup(stringResource(R.string.home_airport)) {
        if (suggestion != null && code.isEmpty()) {
            SupportingText("No home airport selected", Modifier.padding(start = 16.dp, top = 12.dp))
        } else {
            val detail = when {
                airport != null -> airport.location.takeIf { it.isNotBlank() }
                code.isEmpty() || state.resolving -> null
                code == "TEST" -> "Test messages"
                else -> "Airport details unavailable"
            }
            ListItem(
                onClick = open,
                modifier = Modifier.semantics { onClick(label = "Choose home airport", action = null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                contentPadding = PaddingValues(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                supportingContent = detail?.let { { SupportingText(it) } },
                trailingContent = {
                    if (code.isEmpty()) {
                        Icon(painterResource(R.drawable.ic_outline_search_24), null, Modifier.padding(12.dp))
                    } else {
                        IconButton(onClick = { setHome("") }, modifier = Modifier.size(48.dp)) {
                            Icon(painterResource(R.drawable.ic_outline_cancel_24), "Clear home airport")
                        }
                    }
                },
            ) {
                when {
                    airport != null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AirportIdentifier(airport, Modifier.alignByBaseline())
                        Text(airport.name, Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyLarge)
                    }
                    code.isEmpty() -> Text("Choose home airport")
                    else -> Text(code, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (suggestion != null) {
            if (code.isNotEmpty()) HorizontalDivider()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AirportName(suggestion, compact = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { setHome(suggestion.code) }) { Text("Set as home") }
                    TextButton(onClick = open) { Text("Choose another") }
                }
            }
        }
    }
}

@Composable
private fun Startup(values: SettingsValues, change: (FlightSettings.() -> Unit) -> Unit) {
    SettingsGroup("Startup") {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Home screen", style = MaterialTheme.typography.bodyLarge)
            Choices(HomeScreen.entries, values.homeScreen, HomeScreen::label) { change { homeScreen = it } }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        ToggleSetting(
            "Always show nearby", values.alwaysNearby,
            if (values.alwaysNearby) "Open Airports and Weather on Nearby." else "Open Favorites when available.",
        ) { change { alwaysNearby = it } }
    }
}

private val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val localClock = DateTimeFormatter.ofPattern("HH:mm z", Locale.US)

internal fun timePreview(now: Instant, zone: ZoneId): String {
    val utc = clock.format(now.atZone(ZoneOffset.UTC)) + " UTC"
    if (zone.normalized() == ZoneOffset.UTC) return "$utc · Same as local time"
    return "${localClock.format(now.atZone(zone))} · $utc"
}

@Composable
private fun DisplayTime(local: Boolean, choose: (Boolean) -> Unit) {
    SettingsGroup("Display time") {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Choices(listOf(true, false), local, { if (it) "Local" else "UTC" }, choose)
            Text(
                timePreview(Instant.ofEpochMilli(liveTimeMillis()), ZoneId.systemDefault()),
                Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Location(values: SettingsValues, change: (FlightSettings.() -> Unit) -> Unit) {
    SettingsGroup("Location") {
        ToggleSetting(
            "Use GPS", values.useGps,
            if (values.useGps) "Request high accuracy." else "Balance accuracy and battery use.",
        ) { change { useGps = it } }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Nearby radius", style = MaterialTheme.typography.bodyLarge)
            Choices(nearbyRadii, values.radiusNm, { "$it NM" }) { change { radiusNm = it } }
        }
    }
}

@Composable
private fun SupportingText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ToggleSetting(label: String, checked: Boolean, hint: String, toggle: (Boolean) -> Unit) {
    // ListItem's checked overload announces a checkbox. Keep the whole row a single switch.
    ListItem(
        modifier = Modifier.toggleable(checked, role = Role.Switch, onValueChange = toggle),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        supportingContent = { SupportingText(hint) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    ) { Text(label) }
}

@Composable
private fun <T> Choices(options: List<T>, value: T, label: (T) -> String, choose: (T) -> Unit) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val labelWidth = options.maxOf { measurer.measure(label(it), style).size.width }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Allow for the larger tablet typography as well as Android's text scaling.
        val space = maxWidth / options.size - with(LocalDensity.current) { labelWidth.toDp() }
        if (space < 24.dp) {
            Column(Modifier.selectableGroup()) {
                for (option in options) {
                    ListItem(
                        selected = option == value,
                        onClick = { choose(option) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ListItemDefaults.colors(
                            containerColor = Color.Transparent,
                            selectedContainerColor = Color.Transparent,
                            selectedContentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        contentPadding = PaddingValues(0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        leadingContent = { RadioButton(selected = option == value, onClick = null) },
                    ) { Text(label(option)) }
                }
            }
        } else {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                for ([index, option] in options.withIndex()) {
                    SegmentedButton(
                        selected = option == value, onClick = { choose(option) },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        icon = {
                            if (option == value && space >= 44.dp) Icon(
                                painterResource(R.drawable.ic_outline_check_24), null, Modifier.size(18.dp),
                            )
                        },
                    ) { Text(label(option), style = style) }
                }
            }
        }
    }
}
