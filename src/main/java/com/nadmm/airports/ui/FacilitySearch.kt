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

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.nadmm.airports.R
import com.nadmm.airports.data.MIN_SEARCH_LENGTH
import com.nadmm.airports.data.RecentSearches
import com.nadmm.airports.data.searchTerm
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

@Composable
internal fun FacilitySearch(
    placeholder: String,
    hint: String,
    example: String,
    history: RecentSearches? = null,
    feedback: Feedback,
    back: () -> Unit,
    openRecent: (String) -> Unit = {},
    onQuery: (term: String?, submitted: Boolean) -> Unit,
    voiceSearch: Boolean = false,
    splitWhenShort: Boolean = false,
    pinned: @Composable () -> Unit = {},
    matches: @Composable (term: String, submitted: Boolean, submit: () -> Unit) -> Unit,
) {
    val field = rememberTextFieldState()
    val text = field.text.toString().trim()
    val term = text.searchTerm()
    var submittedText by rememberSaveable { mutableStateOf<String?>(null) }
    val submitted = term != null && submittedText == term
    LaunchedEffect(term, submitted) {
        if (!submitted) submittedText = null
        onQuery(term, submitted)
    }

    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val inputMode = LocalInputModeManager.current
    var showKeyboardOnFocus by rememberSaveable { mutableStateOf(true) }
    fun submit(query: String) {
        val value = query.searchTerm() ?: return
        history?.add(RecentSearches.Entry(value))
        submittedText = value
        showKeyboardOnFocus = false
        if (inputMode.inputMode == InputMode.Keyboard) focus.moveFocus(FocusDirection.Down)
        keyboard?.hide()
    }

    fun repeatSearch(query: String) {
        field.setTextAndPlaceCursorAtEnd(query)
        submit(query)
    }

    val voice = if (voiceSearch) rememberVoiceSearch(placeholder, feedback, ::repeatSearch) else null
    Scaffold(
        modifier = Modifier.imePadding(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { FeedbackHost(feedback) },
    ) { padding ->
        SearchLayout(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding), splitWhenShort,
            controls = {
                FacilitySearchField(
                    field, placeholder, back, showKeyboardOnFocus, { showKeyboardOnFocus = it },
                    voice = voice, submit = ::submit,
                )
                pinned()
            },
        ) {
            when {
                text.isEmpty() && history == null -> SearchMessage(hint, example)
                text.isEmpty() && history != null -> {
                    val entries by history.entries.collectAsStateWithLifecycle(
                        initialValue = remember(history) { history.read() },
                    )
                    if (entries.isEmpty()) SearchMessage(hint, example)
                    else RecentSearchList(entries, history::remove, history::clear) { entry ->
                        if (entry.id == null) {
                            repeatSearch(entry.text)
                        } else {
                            focus.clearFocus()
                            history.add(entry)
                            openRecent(entry.id)
                        }
                    }
                }
                term == null -> SearchMessage("Enter at least $MIN_SEARCH_LENGTH characters to search.")
                else -> matches(term, submitted) { submit(term) }
            }
        }
    }
}

/** Lay out the same field and list as the keyboard moves, keeping focus and scroll intact. */
@Composable
internal fun SearchLayout(
    modifier: Modifier, splitWhenShort: Boolean, controls: @Composable () -> Unit, results: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier,
        content = {
            Column { controls() }
            Box { results() }
        },
    ) { children, bounds ->
        val [field, list] = children
        val split = splitWhenShort && bounds.maxWidth >= 600.dp.roundToPx() && bounds.maxHeight < 220.dp.roundToPx()
        val width = if (split) bounds.maxWidth * 2 / 5 else bounds.maxWidth
        val header = field.measure(bounds.copy(minWidth = width, maxWidth = width, minHeight = 0))
        val start = if (split) header.width else 0
        val top = if (split) 0 else header.height
        val body = list.measure(bounds.offset(horizontal = -start, vertical = -top))
        layout(bounds.maxWidth, bounds.maxHeight) {
            header.placeRelative(0, 0)
            body.placeRelative(start, top)
        }
    }
}

@Composable
private fun FacilitySearchField(
    field: TextFieldState, placeholder: String, back: () -> Unit, showKeyboardOnFocus: Boolean,
    setShowKeyboard: (Boolean) -> Unit, voice: (() -> Unit)?, submit: (String) -> Unit,
) {
    val requester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val background = MaterialTheme.colorScheme.surfaceContainerHigh
    // Navigation already presents the expanded search page, including its results and Back action.
    SearchBarDefaults.InputField(
        textFieldState = field,
        searchBarState = rememberSearchBarState(initialValue = SearchBarValue.Expanded),
        onSearch = submit,
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics { contentDescription = placeholder }
            .focusRequester(requester)
            .onFocusChanged {
                // Selecting a result can remove the screen before the IME finishes hiding.
                if (focused && !it.isFocused) setShowKeyboard(false)
                focused = it.isFocused
            },
        placeholder = {
            // The field already announces this label, including while the query is empty.
            Text(placeholder, Modifier.clearAndSetSemantics {}, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        leadingIcon = {
            IconButton(onClick = back) { Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Back") }
        },
        trailingIcon = if (field.text.isNotEmpty()) {
            {
                IconButton(onClick = {
                    field.clearText()
                    setShowKeyboard(true)
                    requester.requestFocus()
                    keyboard?.show()
                }) { Icon(painterResource(R.drawable.ic_cancel_24), "Clear search") }
            }
        } else if (voice != null) {
            {
                // The microphone can be directly under the toolbar button that just opened Search.
                val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
                IconButton(onClick = voice, enabled = lifecycle == Lifecycle.State.RESUMED) {
                    Icon(painterResource(R.drawable.ic_outline_mic_24), "Voice search")
                }
            }
        } else null,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, showKeyboardOnFocus = showKeyboardOnFocus),
        colors = SearchBarDefaults.inputFieldColors(
            focusedContainerColor = background, unfocusedContainerColor = background,
        ),
    )
    LaunchedEffect(requester, ime, density) {
        if (showKeyboardOnFocus) requester.requestFocus()
        // Remember dismissal by Back too. Restoring focus on rotation must not reopen the IME.
        snapshotFlow { ime.getBottom(density) > 0 }.drop(1).collect { visible ->
            if (!visible) setShowKeyboard(false)
        }
    }
}

/** The device's speech activity handles audio. FlightIntel receives only the chosen text. */
@Composable
private fun rememberVoiceSearch(
    prompt: String, feedback: Feedback, submit: (String) -> Unit,
): (() -> Unit)? {
    val context = LocalContext.current
    val intent = remember(context, prompt) {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .takeIf { it.resolveActivity(context.packageManager) != null }
    } ?: return null
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.takeIf(String::isNotBlank)?.let(submit)
        }
    }
    return {
        if (!tryLaunch { launcher.launch(intent) }) feedback.show("Voice search is unavailable")
    }
}

@Composable
private fun RecentSearchList(
    entries: List<RecentSearches.Entry>,
    remove: (RecentSearches.Entry) -> Unit,
    clear: () -> Unit,
    select: (RecentSearches.Entry) -> Unit,
) {
    FacilityList(rememberLazyListState()) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Recent searches", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                val description = stringResource(R.string.clear_recent_searches)
                TextButton(onClick = clear, modifier = Modifier.semantics { contentDescription = description }) {
                    Text("Clear all")
                }
            }
        }
        items(entries, key = { it.id?.let { id -> "id:$id" } ?: "query:${it.text}" }) { entry ->
            ListItem(
                onClick = { select(entry) },
                contentPadding = PaddingValues(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                leadingContent = { Icon(painterResource(R.drawable.ic_outline_history_24), null) },
                supportingContent = entry.detail?.takeIf(String::isNotBlank)?.let { { Text(it) } },
                trailingContent = {
                    IconButton(onClick = { remove(entry) }) {
                        Icon(painterResource(R.drawable.ic_outline_cancel_24), "Remove ${entry.code ?: entry.text} from history")
                    }
                },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    entry.code?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                    Text(entry.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
internal fun SearchMessage(title: String, hint: String? = null, retry: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (retry != null) Button(onClick = retry) { Text("Retry") }
    }
}
