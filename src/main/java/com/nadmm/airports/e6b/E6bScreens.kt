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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.DropdownField
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.ui.FragmentColumn
import com.nadmm.airports.ui.LabeledField
import com.nadmm.airports.ui.Note
import com.nadmm.airports.ui.NumberField
import com.nadmm.airports.ui.NumberKeys
import com.nadmm.airports.ui.ResultField
import com.nadmm.airports.ui.SectionTitle
import java.text.DecimalFormat

private val textsSaver = listSaver<SnapshotStateList<String>, String>(
    save = { it.toList() },
    restore = { it.toMutableStateList() },
)

/**
 * A calculator: its inputs down the left, its results down the right,
 * worked out as the pilot types, and a note below.
 */
@Composable
fun E6bCalculatorScreen(calculator: E6bCalculator) {
    val texts = rememberSaveable(calculator.key, saver = textsSaver) {
        calculator.inputs.map { (it as? NumberInput)?.initial ?: "" }.toMutableStateList()
    }
    val state = calculator.evaluate(texts)
    val lastNumber = calculator.inputs.indexOfLast { it is NumberInput }
    val spacing = dimensionResource(R.dimen.item_spacing)
    FragmentColumn {
        SectionTitle(calculator.title)
        Row(horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.item_padding))) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing)) {
                calculator.inputs.forEachIndexed { i, input ->
                    LabeledField(stringResource(input.label)) {
                        when (input) {
                            is NumberInput -> NumberField(
                                value = texts[i],
                                onValueChange = { texts[i] = it },
                                modifier = Modifier.fillMaxWidth(),
                                unit = input.unit?.let { stringResource(it) },
                                keys = input.keys,
                                error = state.errors[i],
                                imeAction = if (i == lastNumber) ImeAction.Done else ImeAction.Next,
                            )
                            is ChoiceInput -> DropdownField(
                                options = input.choices.map { it.first },
                                selected = texts[i].ifEmpty { null },
                                onSelect = { texts[i] = it },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing)) {
                calculator.outputs.forEachIndexed { i, output ->
                    LabeledField(output.label?.let { stringResource(it) }) {
                        ResultField(
                            value = state.values[i],
                            modifier = Modifier.fillMaxWidth(),
                            unit = output.unit?.let { stringResource(it) },
                        )
                    }
                }
            }
        }
        state.message?.let { Note(it) }
    }
}

/** Room for the equals sign between the two values, and under it in the other rows */
private val equalsWidth = 40.dp

/**
 * Converts a value from one unit to another of the same category: the
 * category first, then the value and its unit on the left, and the unit
 * to convert it to on the right.
 */
@Composable
fun UnitConverterScreen() {
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var fromIndex by rememberSaveable { mutableIntStateOf(0) }
    var toIndex by rememberSaveable { mutableIntStateOf(1) }
    var value by rememberSaveable { mutableStateOf("") }
    val units = category?.let(measureUnits::getValue).orEmpty()
    val from = units.getOrNull(fromIndex)
    val to = units.getOrNull(toIndex)
    val format = remember { DecimalFormat("#,##0.###") }
    val result = if (from != null && to != null) {
        value.toDoubleOrNull()?.let { format.format(from.convert(it, to)) }.orEmpty()
    } else ""

    FragmentColumn {
        Row {
            DropdownField(
                options = measureUnits.keys.toList(),
                selected = category,
                onSelect = {
                    category = it
                    fromIndex = 0
                    toIndex = 1
                    value = ""
                },
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.category),
            )
            Spacer(Modifier.width(equalsWidth))
            Spacer(Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.weight(1f),
                keys = if (from?.signed == true) NumberKeys.SignedDecimal else NumberKeys.Decimal,
                imeAction = ImeAction.Done,
            )
            Text(
                stringResource(R.string.equal),
                modifier = Modifier.width(equalsWidth),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            ResultField(result, Modifier.weight(1f))
        }
        Row {
            DropdownField(
                options = units,
                selected = from,
                onSelect = { fromIndex = units.indexOf(it) },
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.from),
            )
            Spacer(Modifier.width(equalsWidth))
            DropdownField(
                options = units,
                selected = to,
                onSelect = { toIndex = units.indexOf(it) },
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.to),
            )
        }
    }
}

@Preview(name = "Calculator, light")
@Preview(name = "Calculator, dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CalculatorPreview() {
    FlightIntelTheme {
        Surface {
            E6bCalculatorScreen(E6bMenus.find("cross_wind") as E6bCalculator)
        }
    }
}

@Preview(name = "Unit converter, light")
@Preview(name = "Unit converter, dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun UnitConverterPreview() {
    FlightIntelTheme {
        Surface {
            UnitConverterScreen()
        }
    }
}
