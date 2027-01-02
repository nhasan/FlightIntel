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
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.DropdownField
import com.nadmm.airports.ui.FlightIntelChoiceChip
import com.nadmm.airports.ui.NumberField
import com.nadmm.airports.ui.ScreenPadding
import com.nadmm.airports.ui.screenLayout

@Composable
internal fun UnitConverterScreen(
    conversion: Conversion, amount: TextFieldState, update: ((Conversion) -> Conversion) -> Unit,
) {
    val focus = LocalFocusManager.current
    val layout = screenLayout
    val category: (String) -> Unit = { name ->
        focus.clearFocus()
        update { it.select(name) }
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val across = layout.isTablet && layout.e6bSideBySide(maxWidth)
        val width = if (layout.isTablet) 960.dp * layout.fontScale.coerceAtLeast(1f) else 672.dp
        Column(
            Modifier.widthIn(max = width).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(ScreenPadding),
        ) {
            if (layout.isTablet) {
                Column {
                    Text(
                        stringResource(R.string.category), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (name in measureUnits.keys) {
                            FlightIntelChoiceChip(name, name == conversion.category) { category(name) }
                        }
                    }
                }
            } else {
                DropdownField(
                    measureUnits.keys.toList(), conversion.category, category,
                    Modifier.fillMaxWidth(), stringResource(R.string.category),
                )
            }
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                ConversionFields(conversion, amount, update, across)
            }
        }
    }
}

@Composable
private fun ConversionFields(
    conversion: Conversion, amount: TextFieldState, update: ((Conversion) -> Conversion) -> Unit, across: Boolean,
) {
    val focus = LocalFocusManager.current
    val from = @Composable {
        DropdownField(
            conversion.units, conversion.from, { from -> update { it.selectFrom(it.units.indexOf(from)) } },
            Modifier.fillMaxWidth(), stringResource(R.string.from),
        )
    }
    val to = @Composable {
        DropdownField(
            conversion.units, conversion.to, { to -> update { it.selectTo(it.units.indexOf(to)) } },
            Modifier.fillMaxWidth(), stringResource(R.string.to),
        )
    }
    val input = @Composable {
        NumberField(
            "Value", amount, Modifier.fillMaxWidth(),
            keys = conversion.keys, error = conversion.error, imeAction = ImeAction.Done,
        )
    }
    val result = @Composable {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text("Result", style = MaterialTheme.typography.bodyMedium)
            ResultValue(conversion.result)
        }
    }
    val swap = @Composable {
        FilledTonalButton(
            onClick = {
                focus.clearFocus()
                update(Conversion::swap)
            },
            enabled = conversion.from !== conversion.to && (conversion.input.isBlank() || conversion.result.isNotEmpty()),
        ) {
            Icon(painterResource(R.drawable.ic_outline_swap_vert_24), null, if (across) Modifier.rotate(90f) else Modifier)
            Text("Swap", Modifier.padding(start = 8.dp))
        }
    }
    val content = Modifier.fillMaxWidth().padding(ScreenPadding)
    val spacing = Arrangement.spacedBy(12.dp)
    if (across) {
        Row(content, horizontalArrangement = spacing) {
            Column(Modifier.weight(1f), verticalArrangement = spacing) {
                from()
                input()
            }
            Column(Modifier.align(Alignment.CenterVertically)) { swap() }
            Column(Modifier.weight(1f), verticalArrangement = spacing) {
                to()
                result()
            }
        }
    } else {
        Column(content, verticalArrangement = spacing) {
            ConversionRow(input, from)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = spacing) {
                HorizontalDivider(Modifier.weight(1f))
                swap()
                HorizontalDivider(Modifier.weight(1f))
            }
            ConversionRow(result, to)
        }
    }
}

@Composable
private fun ConversionRow(amount: @Composable () -> Unit, unit: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 272.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1.2f)) { amount() }
                Column(Modifier.weight(1f)) { unit() }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                unit()
                amount()
            }
        }
    }
}
