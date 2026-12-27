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

package com.nadmm.airports.e6b

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.DropdownField
import com.nadmm.airports.ui.NumberField

@Composable
internal fun CalculatorScreen(
    calculator: E6bCalculator,
    texts: List<String>,
    onEnter: (Int, String) -> Unit,
    onGradientUnit: ((Boolean) -> Unit)?,
) {
    val state = remember(calculator, texts) { calculator.evaluate(texts) }
    val readings = calculator.readings(state)
    val config = LocalConfiguration.current
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val landscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
        val paired = maxWidth >= 600.dp * scale
        val across = landscape && config.smallestScreenWidthDp < 600 && paired
        if (across) {
            val compact = calculator.inputs.size > 2 && maxWidth >= 820.dp * scale
            Row(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Inputs(
                    calculator, texts, state, onEnter, onGradientUnit, paired = compact,
                    modifier = Modifier.weight(if (compact) 1.35f else 1f)
                        .verticalScroll(scroll).padding(vertical = 8.dp),
                )
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                    Results(readings, state.message)
                }
            }
        } else {
            // In a short window scroll the whole page, so the card cannot crowd out a field.
            val pin = maxHeight >= 340.dp * scale && maxWidth >= 340.dp * scale
            val page = Modifier.widthIn(max = 840.dp).fillMaxSize()
            Column(
                (if (pin) page else page.verticalScroll(scroll)).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Results(readings, state.message)
                Inputs(
                    calculator, texts, state, onEnter, onGradientUnit, paired = paired,
                    modifier = (if (pin) Modifier.weight(1f).verticalScroll(scroll) else Modifier).padding(bottom = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun Inputs(
    calculator: E6bCalculator,
    texts: List<String>,
    state: E6bCalculator.State,
    onEnter: (Int, String) -> Unit,
    onGradientUnit: ((Boolean) -> Unit)?,
    paired: Boolean,
    modifier: Modifier,
) {
    val focus = LocalFocusManager.current
    val last = calculator.inputs.indexOfLast { it is NumberInput }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Inputs", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        if (onGradientUnit != null) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(R.string.ftpnm, R.string.pct).forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = (calculator === E6bMenus.climbPercent) == (index == 1),
                        onClick = {
                            focus.clearFocus()
                            onGradientUnit(index == 1)
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                    ) { Text(stringResource(label)) }
                }
            }
        }
        val count = if (paired) 2 else 1
        for (start in calculator.inputs.indices step count) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (i in start until minOf(start + count, calculator.inputs.size)) {
                    val input = calculator.inputs[i]
                    val label = stringResource(input.label)
                    when (input) {
                        is NumberInput -> NumberField(
                            label = label, value = texts[i], onValueChange = { onEnter(i, it) },
                            modifier = Modifier.weight(1f), unit = input.unit?.let { stringResource(it) },
                            keys = input.keys, error = state.errors[i],
                            imeAction = if (i == last) ImeAction.Done else ImeAction.Next,
                        )
                        is ChoiceInput -> DropdownField(
                            options = input.choices.map { it.first }, selected = texts[i].ifEmpty { null },
                            onSelect = { onEnter(i, it) }, modifier = Modifier.weight(1f), label = label,
                        )
                    }
                }
            }
        }
        calculator.note?.let {
            Text(
                it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Results(readings: List<Reading>, warning: String?) {
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        BoxWithConstraints(Modifier.padding(16.dp)) {
            // Wind angles fit more compact columns than a gradient with a ft/NM suffix.
            val cellWidth = if (readings.size == 3) 96.dp else 132.dp
            val stack = readings.size > 1 && maxWidth < cellWidth * readings.size * scale
            val twoLines = readings.size == 3 && maxWidth < 368.dp * scale
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (stack) {
                    for (reading in readings) {
                        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                            Text(
                                stringResource(reading.label), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            ReadingValue(reading)
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (reading in readings) {
                            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                                Text(
                                    stringResource(reading.label), minLines = if (twoLines) 2 else 1,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                ReadingValue(reading)
                            }
                        }
                    }
                }
                if (warning != null) Text(
                    warning, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun ReadingValue(reading: Reading) {
    Column {
        ResultValue(reading.value, reading.unit?.let { stringResource(it) })
        // Keep fields in place when the last digit adds a direction or a total in minutes.
        if (reading.detail != null || reading.label == R.string.xwnd || reading.label == R.string.wca ||
            reading.unit == R.string.min
        ) {
            val suffix = reading.detailUnit?.let { " " + stringResource(it) }.orEmpty()
            val detail = reading.detail?.ifEmpty { "—" }.orEmpty()
            Text(detail + suffix, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun ResultValue(value: String, unit: String? = null) {
    val text = buildAnnotatedString {
        append(value.ifEmpty { "—" })
        if (unit != null) {
            withStyle(SpanStyle(fontSize = MaterialTheme.typography.bodyLarge.fontSize)) {
                if (!unit.startsWith("°") && unit != "%") append(" ")
                append(unit.replace("/", "/\u2060"))
            }
        }
    }
    Text(text, style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"))
}
