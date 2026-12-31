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

package com.nadmm.airports.afd

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.SearchFieldState
import com.nadmm.airports.ui.facilityCardColors

@Composable
internal fun RemarkFind(total: Int, matches: Int, search: SearchFieldState, revealRemarks: () -> Unit) {
    // Show the keyboard on a tap, never when restoring the list or scrolling back to the heading.
    var opening by remember { mutableStateOf(false) }
    if (!search.open) {
        TextButton(onClick = {
            opening = true
            revealRemarks()
            search.open()
        }, modifier = Modifier.padding(start = 8.dp)) {
            Icon(painterResource(R.drawable.ic_outline_search_24), null, Modifier.size(18.dp))
            Text("Find", Modifier.padding(start = 6.dp))
        }
        return
    }

    val requester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    OutlinedTextField(
        state = search.field,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(requester),
        label = { Text("Find in remarks") },
        trailingIcon = {
            IconButton(onClick = {
                focus.clearFocus()
                search.close()
            }) {
                Icon(painterResource(R.drawable.ic_cancel_24), "Close search")
            }
        },
        supportingText = if (search.field.text.isBlank()) null else {
            {
                Text(
                    if (matches == 0) "No matching remarks" else "$matches of $total remarks",
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        onKeyboardAction = { focus.clearFocus() },
    )
    LaunchedEffect(requester) {
        if (opening) {
            opening = false
            requester.requestFocus()
        }
    }
}

@Composable
internal fun AdditionalRemark(remark: RemarkMatch, last: Boolean) {
    val colors = MaterialTheme.colorScheme
    val highlight = SpanStyle(color = colors.onTertiaryContainer, background = colors.tertiaryContainer)
    val text = buildAnnotatedString {
        append(remark.text)
        for (range in remark.ranges) addStyle(highlight, range.first, range.last + 1)
    }
    Box(
        Modifier.fillMaxWidth().background(facilityCardColors().containerColor)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (last) 12.dp else 0.dp),
    ) {
        RemarkRow {
            SelectionContainer { Text(text, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
