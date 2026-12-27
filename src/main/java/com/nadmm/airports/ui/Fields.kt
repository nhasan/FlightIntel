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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R

/** The keys a number field's keyboard offers */
enum class NumberKeys(val decimal: Boolean, val signed: Boolean) {
    Whole(decimal = false, signed = false),
    Decimal(decimal = true, signed = false),
    SignedWhole(decimal = false, signed = true),
    SignedDecimal(decimal = true, signed = true),
}

/** The unit stays visible even with an empty field. Focusing an existing value selects it. */
@Composable
internal fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    unit: String? = null,
    keys: NumberKeys = NumberKeys.Decimal,
    error: String? = null,
    imeAction: ImeAction = ImeAction.Next,
) {
    val focus = LocalFocusManager.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    var selection by remember { mutableStateOf(TextRange.Zero) }
    LaunchedEffect(focused) {
        if (focused) selection = TextRange(0, value.length)
    }
    val clear = focused && value.isNotEmpty()
    val field = @Composable {
        OutlinedTextField(
            value = TextFieldValue(value, selection),
            onValueChange = { edit ->
                selection = edit.selection
                // Bound saved text without silently calculating with a truncated paste.
                if (edit.text != value) onValueChange(if (edit.text.length <= 64) edit.text else edit.text.take(64) + "…")
            },
            modifier = modifier,
            label = { Text(label) },
            textStyle = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            trailingIcon = if (unit == null && !clear) null else {
                {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (clear) {
                            IconButton(
                                onClick = { onValueChange("") },
                                modifier = Modifier.focusProperties { canFocus = false },
                            ) {
                                Icon(painterResource(R.drawable.ic_cancel_24), stringResource(R.string.clear_text))
                            }
                        }
                        if (unit != null) {
                            Text(unit, Modifier.padding(end = 16.dp), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            supportingText = error?.let { { Text(it) } },
            isError = error != null,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (keys.decimal) KeyboardType.Decimal else KeyboardType.Number,
                imeAction = imeAction,
            ),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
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
    val focus = LocalFocusManager.current
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = {
            if (it) focus.clearFocus()
            expanded = it
        },
        modifier = modifier,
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
