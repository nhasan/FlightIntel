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

package com.nadmm.airports.checklists.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.nadmm.airports.R
import com.nadmm.airports.checklists.ChecklistError
import com.nadmm.airports.checklists.viewer.ChecklistReader
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.screenInsets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChecklistEditorScreen(
    model: ChecklistEditorViewModel,
    onSaved: (Long) -> Unit,
    onLeave: () -> Unit,
) {
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var preview by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val owner = LocalLifecycleOwner.current
    val focus = LocalFocusManager.current
    val id = model.savedId
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { model.flush() }
    LaunchedEffect(owner, id) {
        if (id != null) owner.lifecycle.withResumed { onSaved(id) }
    }

    fun close() {
        when {
            model.saving -> return
            preview -> preview = false
            model.hasChanges -> confirmDiscard = true
            else -> onLeave()
        }
    }
    BackHandler(enabled = preview || model.hasChanges || model.saving, onBack = ::close)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val wide = maxWidth >= 740.dp * scale
        val previewOnly = preview && !wide
        val validation = model.validation
        val field = model.field
        val compact = maxWidth < 376.dp * scale
        Scaffold(
            contentWindowInsets = screenInsets,
            topBar = {
                TopAppBar(
                    title = {
                        val title = when {
                            previewOnly -> "Preview"
                            compact -> model.action
                            else -> "${model.action} checklist"
                        }
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    navigationIcon = {
                        IconButton(onClick = ::close, enabled = !model.saving) {
                            Icon(painterResource(R.drawable.ic_outline_arrow_back_24), contentDescription = "Back")
                        }
                    },
                    actions = {
                        TextButton(
                            enabled = !model.saving && (preview || validation?.preview != null),
                            onClick = {
                                if (!wide) focus.clearFocus()
                                preview = !preview
                            },
                        ) {
                            Text(when {
                                previewOnly -> "Edit"
                                preview -> "Hide preview"
                                else -> "Preview"
                            })
                        }
                        TextButton(onClick = model::save, enabled = model.canSave) {
                            Text(stringResource(R.string.checklist_save))
                        }
                    },
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                val inset = Modifier.padding(horizontal = 16.dp)
                if (field == null) {
                    when {
                        model.missing -> InlineFeedback("This checklist is no longer available", inset,
                            actionLabel = "Back", onAction = onLeave)
                        model.readFailed -> InlineFeedback("Couldn’t read the checklist or draft", inset,
                            onAction = model::load)
                        else -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    return@Column
                }
                if (model.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (model.saveFailed) {
                    InlineFeedback("Couldn’t save the checklist", inset, onAction = model::save)
                } else if (model.draftFailed) {
                    InlineFeedback("Couldn’t keep a copy of this draft", inset, onAction = model::flush)
                }
                Row(Modifier.fillMaxSize()) {
                    if (!previewOnly) {
                        Editor(field, scroll, validation, model.saving, Modifier.weight(1f))
                    }
                    if (preview) {
                        if (wide) VerticalDivider()
                        Column(Modifier.weight(1f)) {
                            if (validation?.preview != null) {
                                ChecklistReader(validation.preview)
                            } else {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(if (validation == null) "Checking…" else "Fix the text to preview this checklist")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            text = { Text("Discard your changes to this checklist?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    model.discard()
                    onLeave()
                }) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") }
            },
        )
    }
}

@Composable
private fun Editor(
    field: TextFieldState,
    scroll: ScrollState,
    validation: Validation?,
    saving: Boolean,
    modifier: Modifier,
) {
    val requester = remember { FocusRequester() }
    var help by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(modifier.padding(horizontal = 16.dp)) {
        val compact = maxHeight < 200.dp
        val helpHeight = maxHeight / 3
        Column(Modifier.fillMaxSize()) {
            if (!compact) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { help = !help },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Formatting help", style = MaterialTheme.typography.labelLarge)
                    Icon(painterResource(R.drawable.ic_outline_expand_more_24),
                        contentDescription = if (help) "Collapse" else "Expand",
                        modifier = Modifier.rotate(if (help) 180f else 0f))
                }
                if (help) {
                    Text(
                        "# Name     > Note\n== Normal or == Emergency\n## Section\nItem -- Response\n! Memory item     // Comment",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.heightIn(max = helpHeight).verticalScroll(rememberScrollState())
                            .padding(bottom = 8.dp),
                    )
                }
            }
            val monospace = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
            OutlinedTextField(
                state = field,
                scrollState = scroll,
                readOnly = saving,
                textStyle = monospace,
                placeholder = { Text(stringResource(R.string.checklist_edit_hint), style = monospace) },
                isError = validation?.errors?.isNotEmpty() == true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    autoCorrectEnabled = false,
                ),
                modifier = Modifier.weight(1f).fillMaxWidth().focusRequester(requester),
            )
            ValidationStatus(validation) { line ->
                requester.requestFocus()
                field.edit { selection = lineSelection(field.text, line) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ValidationStatus(validation: Validation?, jump: (Int) -> Unit) {
    val errors = validation?.errors.orEmpty()
    var showAll by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (errors.isEmpty()) {
            val text = when {
                validation == null -> "Checking…"
                validation.preview == null -> "Start with # followed by the checklist name"
                else -> validation.summary
            }
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Problem(errors.first(), jump, Modifier.weight(1f), maxLines = 2)
            if (errors.size > 1) {
                TextButton(onClick = { showAll = true }) { Text("All (${errors.size})") }
            }
        }
    }
    if (showAll && errors.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { showAll = false }) {
            LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                item { Text("Lines to fix", style = MaterialTheme.typography.titleLarge) }
                items(errors) { error ->
                    Problem(error, { line -> showAll = false; jump(line) }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Problem(error: ChecklistError, jump: (Int) -> Unit, modifier: Modifier, maxLines: Int = Int.MAX_VALUE) {
    Box(
        modifier.heightIn(min = 48.dp).clickable(onClickLabel = "Go to line ${error.line}") { jump(error.line) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(error.toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
            maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}
