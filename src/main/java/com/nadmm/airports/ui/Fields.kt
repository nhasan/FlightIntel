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

import android.text.InputType
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R

/** The keys a number field's keyboard offers */
enum class NumberKeys(val decimal: Boolean, val signed: Boolean) {
    Whole(decimal = false, signed = false),
    Decimal(decimal = true, signed = false),
    SignedWhole(decimal = false, signed = true),
    SignedDecimal(decimal = true, signed = true),
}

/**
 * A field to type a number in, outlined, with [unit] as its label. While it
 * has focus and holds text, a button at its end clears it. [error], when
 * given, marks the field and shows below it.
 */
@Composable
fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    unit: String? = null,
    keys: NumberKeys = NumberKeys.Decimal,
    error: String? = null,
    imeAction: ImeAction = ImeAction.Next,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val field = @Composable {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.padding(top = roomForLabel(unit)),
            label = unit?.let { { Text(it) } },
            trailingIcon = if (focused && value.isNotEmpty()) {
                {
                    IconButton(onClick = { onValueChange("") }) {
                        Icon(painterResource(R.drawable.ic_cancel_24), stringResource(R.string.clear_text))
                    }
                }
            } else null,
            supportingText = error?.let { { Text(it) } },
            isError = error != null,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (keys.decimal) KeyboardType.Decimal else KeyboardType.Number,
                imeAction = imeAction,
            ),
            singleLine = true,
            interactionSource = interactionSource,
        )
    }
    if (keys.signed) SignedNumberInput(field) else field()
}

/**
 * Compose has no keyboard type for signed numbers, so this asks the
 * keyboard for a minus key itself, for the text fields in [content].
 */
@Composable
private fun SignedNumberInput(content: @Composable () -> Unit) {
    InterceptPlatformTextInput(
        interceptor = { request, nextHandler ->
            val signed = PlatformTextInputMethodRequest { outAttributes ->
                request.createInputConnection(outAttributes).also {
                    outAttributes.inputType = outAttributes.inputType or InputType.TYPE_NUMBER_FLAG_SIGNED
                }
            }
            nextHandler.startInputMethod(signed)
        },
        content = content,
    )
}

/**
 * An outlined field with a label sets aside the top half of the label's
 * line for it, where the label sits on the outline. One without a label
 * gets the same room here, so fields with and without one line up.
 */
@Composable
private fun roomForLabel(label: String?): Dp =
    if (label != null) 0.dp else with(LocalDensity.current) {
        (MaterialTheme.typography.bodySmall.lineHeight / 2).toDp()
    }

/** A computed value, in a field like the ones it is computed from, but not editable */
@Composable
fun ResultField(value: String, modifier: Modifier = Modifier, unit: String? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = {},
        modifier = modifier.padding(top = roomForLabel(unit)),
        readOnly = true,
        label = unit?.let { { Text(it) } },
        singleLine = true,
    )
}

/** A field that offers [options] in a menu below it, showing the [selected] one */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> DropdownField(
    options: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    text: (T) -> String = { it.toString() },
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier.padding(top = roomForLabel(label)),
    ) {
        OutlinedTextField(
            value = selected?.let(text) ?: "",
            onValueChange = {},
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            readOnly = true,
            label = label?.let { { Text(it) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(text(option)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

/** A field with [label] above it, as the views' screens set a TextMedium over a field */
@Composable
fun LabeledField(label: String?, modifier: Modifier = Modifier, field: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.item_spacing) / 2)) {
        label?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        field()
    }
}

/** What a screen, or a part of one, is about, in the primary color */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.bodyLarge,
    )
}

/** A note about the screen, smaller and lighter than its content */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
    )
}
