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

package com.nadmm.airports.checklists

import android.app.Application
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.rememberFeedback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The checklist editor, which works on the plain-text format: a new
 * checklist, one being edited, or the text of a file being imported. It
 * checks the text as the pilot types, saves only text that reads cleanly,
 * and asks before discarding changes.
 */
class ChecklistEditActivity : ActivityBase() {
    private val model: ChecklistEditViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FlightIntelTheme {
                ChecklistEditScreen(model, onSaved = ::saved, onLeave = ::leave)
            }
        }
    }

    private fun saved(id: Long, wasNew: Boolean) {
        if (wasNew) {
            // Show the new checklist, as the editor's Back would only lead to the list
            startActivity(ChecklistActivity.newIntent(this, id))
            finish()
        } else {
            leave()
        }
    }

    /** Closes the editor, back to the checklist when it was opened from there. */
    private fun leave() {
        val id = model.checklistId
        if (id != null && intent.getBooleanExtra(EXTRA_REOPEN, false)) {
            startActivity(ChecklistActivity.newIntent(this, id))
        }
        finish()
    }

    companion object {
        const val EXTRA_ID = "checklist_id"
        const val EXTRA_TEXT = "checklist_text"
        // Set when opened from the checklist, which the editor goes back to
        const val EXTRA_REOPEN = "checklist_reopen"

        fun newIntent(context: Context) = Intent(context, ChecklistEditActivity::class.java)

        fun editIntent(context: Context, id: Long, reopen: Boolean = false): Intent =
            newIntent(context).putExtra(EXTRA_ID, id).putExtra(EXTRA_REOPEN, reopen)

        fun importIntent(context: Context, text: String): Intent =
            newIntent(context).putExtra(EXTRA_TEXT, text)
    }
}

/** What the editor says below the text: what it makes, or what's wrong with it. */
sealed interface EditStatus {
    val text: String

    data class Info(override val text: String) : EditStatus
    data class Problems(override val text: String) : EditStatus
    data object Missing : EditStatus {
        override val text = "This checklist is no longer available"
    }
}

class ChecklistEditViewModel(application: Application, private val saved: SavedStateHandle) :
    AndroidViewModel(application) {

    private val store = ChecklistStore(DatabaseManager.instance(application).userDataDb)

    /** The checklist being edited, once there is one: null for a new or imported one. */
    var checklistId: Long? = saved.get<Long>(ChecklistEditActivity.EXTRA_ID)?.takeIf { it >= 0 }
        private set

    val title = when {
        checklistId != null -> "Edit checklist"
        saved.contains(ChecklistEditActivity.EXTRA_TEXT) -> "Import checklist"
        else -> "New checklist"
    }

    /** The text, or null while a checklist's text is read. */
    var text by mutableStateOf(saved.get<String>(TEXT))
        private set

    // The text as it was saved, to tell whether there are changes to lose
    private var savedText: String
        get() = saved[SAVED_TEXT] ?: ""
        set(value) { saved[SAVED_TEXT] = value }

    var status by mutableStateOf<EditStatus>(EditStatus.Info(""))
        private set

    val hasChanges get() = (text ?: "") != savedText

    private val _events = Channel<EditEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    var saving by mutableStateOf(false)
        private set
    private var checking: Job? = null

    init {
        if (text == null) {
            if (checklistId != null) {
                load()
            } else {
                updateText(saved.get<String>(ChecklistEditActivity.EXTRA_TEXT) ?: "")
                check()
            }
        } else {
            check()
        }
    }

    fun load() {
        val id = checklistId ?: return
        status = EditStatus.Info("")
        viewModelScope.launch {
            val stored = try {
                withContext(Dispatchers.IO) { store.text(id) }
            } catch (_: SQLiteException) {
                status = EditStatus.Problems("Couldn’t read the checklist")
                return@launch
            }
            if (stored == null) {
                status = EditStatus.Missing
                return@launch
            }
            savedText = stored
            updateText(stored)
            check()
        }
    }

    fun onTextChange(value: String) {
        updateText(value)
        // Check the text once the pilot pauses typing
        checking?.cancel()
        checking = viewModelScope.launch {
            delay(CHECK_DELAY_MS)
            check()
        }
    }

    private fun updateText(value: String) {
        text = value
        // Kept for the editor's return after Android ends the app behind it
        saved[TEXT] = value
    }

    private fun check() {
        val text = text ?: return
        if (text.isBlank()) {
            status = EditStatus.Info("Start with the checklist's name, such as # N12345 Cessna 172S")
            return
        }
        val result = ChecklistFormat.parse(text)
        val checklist = result.checklist
        status = if (checklist != null) {
            val items = checklist.sections.sumOf { it.items.size }
            EditStatus.Info("${plural(checklist.sections.size, "section")}, " +
                "${plural(items, "item")}. Ready to save.")
        } else {
            val shown = result.errors.take(MAX_ERRORS_SHOWN).joinToString("\n")
            val more = result.errors.size - MAX_ERRORS_SHOWN
            EditStatus.Problems(if (more > 0) "$shown\nand ${plural(more, "more problem")}" else shown)
        }
    }

    fun save() {
        if (saving) return
        val text = text ?: return
        checking?.cancel()
        check()
        val checklist = ChecklistFormat.parse(text).checklist
        if (checklist == null) {
            viewModelScope.launch { _events.send(EditEvent.Message("Fix the lines listed below the text first")) }
            return
        }
        saving = true
        viewModelScope.launch {
            val wasNew = checklistId == null
            val id = try {
                withContext(Dispatchers.IO) { store.save(checklistId, checklist) }
            } catch (_: SQLiteException) {
                saving = false
                _events.send(EditEvent.SaveFailed)
                return@launch
            }
            checklistId = id
            savedText = text
            saving = false
            _events.send(EditEvent.Saved(id, wasNew))
        }
    }

    private fun plural(count: Int, noun: String) = if (count == 1) "1 $noun" else "$count ${noun}s"

    companion object {
        private const val TEXT = "text"
        private const val SAVED_TEXT = "saved_text"
        private const val CHECK_DELAY_MS = 400L
        private const val MAX_ERRORS_SHOWN = 5
    }
}

sealed interface EditEvent {
    data object SaveFailed : EditEvent
    data class Saved(val id: Long, val wasNew: Boolean) : EditEvent
    data class Message(val text: String) : EditEvent
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChecklistEditScreen(
    model: ChecklistEditViewModel,
    onSaved: (id: Long, wasNew: Boolean) -> Unit,
    onLeave: () -> Unit,
) {
    val feedback = rememberFeedback()
    var confirmDiscard by remember { mutableStateOf(false) }
    val close = { if (model.hasChanges) confirmDiscard = true else onLeave() }

    LaunchedEffect(model) {
        model.events.collect { event ->
            when (event) {
                is EditEvent.Saved -> onSaved(event.id, event.wasNew)
                is EditEvent.Message -> feedback.show(event.text)
                EditEvent.SaveFailed -> feedback.offer("Couldn’t save the checklist", "Retry", perform = model::save)
            }
        }
    }
    BackHandler(onBack = close)

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text(model.title) },
                navigationIcon = {
                    IconButton(onClick = close) {
                        Icon(painterResource(R.drawable.ic_outline_arrow_back_24), contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = model::save, enabled = model.text != null && !model.saving) {
                        Icon(painterResource(R.drawable.ic_outline_check_24),
                            contentDescription = stringResource(R.string.checklist_save))
                    }
                },
            )
        },
        snackbarHost = { FeedbackHost(feedback) },
    ) { padding ->
        // Above the keyboard while it shows, so the status under the text
        // stays in view as the pilot types
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
        ) {
            val status = model.status
            if (model.text == null) {
                when (status) {
                    is EditStatus.Info -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    is EditStatus.Problems -> InlineFeedback(
                        status.text, Modifier.padding(start = 16.dp, end = 8.dp), onAction = model::load,
                    )
                    EditStatus.Missing -> InlineFeedback(
                        status.text, Modifier.padding(start = 16.dp, end = 8.dp), actionLabel = "Back", onAction = onLeave,
                    )
                }
                return@Column
            }
            Text(
                "# name   == Normal or Emergency   ## section   " +
                    "item -- response   ! memory item   // comment",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            val monospace = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
            OutlinedTextField(
                value = model.text ?: "",
                onValueChange = model::onTextChange,
                readOnly = model.saving,
                textStyle = monospace,
                placeholder = { Text(stringResource(R.string.checklist_edit_hint), style = monospace) },
                isError = status is EditStatus.Problems,
                supportingText = { Text(status.text) },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    autoCorrectEnabled = false,
                ),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            text = { Text("Discard your changes to this checklist?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onLeave()
                }) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") }
            },
        )
    }
}
