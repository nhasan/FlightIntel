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

package com.nadmm.airports.checklists.list

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.checklists.ChecklistFiles
import com.nadmm.airports.checklists.ChecklistSummary
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the list screen does that it can't do itself, or says to the pilot. */
internal sealed interface ChecklistListEvent {
    data class Open(val id: Long) : ChecklistListEvent
    data class Share(val intent: Intent) : ChecklistListEvent
    data class Message(val text: String) : ChecklistListEvent
}

internal class ChecklistListViewModel(application: Application, private val saved: SavedStateHandle) :
    AndroidViewModel(application) {

    val repository = (application as com.nadmm.airports.Application).checklists
    var busy by mutableStateOf(false)
        private set

    /** The checklists, or null until they're read. */
    var checklists by mutableStateOf<List<ChecklistSummary>?>(null)
        private set

    var readFailed by mutableStateOf(false)
        private set

    private val _events = Channel<ChecklistListEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    // An import can finish while the drawer or Settings covers the list. Keep only its draft key
    // until the list actually opens the editor, including across task restoration.
    val pendingImport = saved.getStateFlow<String?>(PENDING_IMPORT, null)

    fun openedImport(key: String) {
        if (pendingImport.value == key) saved[PENDING_IMPORT] = null
    }

    // The checklist whose text is being saved to a file the pilot picks,
    // kept while the picker shows, which can outlast this process
    var savingId: Long?
        get() = saved[SAVING_ID]
        set(value) { saved[SAVING_ID] = value }

    private fun accessStore(error: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                action()
            } catch (_: SQLiteException) {
                _events.send(ChecklistListEvent.Message(error))
            } catch (_: IOException) {
                _events.send(ChecklistListEvent.Message(error))
            } finally {
                busy = false
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                checklists = repository.list()
                readFailed = false
            } catch (_: SQLiteException) {
                readFailed = true
            }
        }
    }

    /** Opens the editor with the file's text, to check and save it. */
    fun import(uri: Uri) {
        accessStore("Couldn’t prepare this import. Check available storage") {
            withContext(Dispatchers.IO) { ChecklistFiles.read(getApplication(), uri) }
                .onSuccess { text ->
                    val key = UUID.randomUUID().toString()
                    repository.drafts.write(key, text).await()
                    saved[PENDING_IMPORT] = key
                }
                .onFailure { failure ->
                    val message = when (failure) {
                        is ChecklistFiles.TooLarge -> "Choose a checklist file up to 1 MB"
                        is SecurityException -> "Access denied. Choose the checklist file again"
                        else -> "Couldn’t read this file. Choose a checklist text file"
                    }
                    _events.send(ChecklistListEvent.Message(message))
                }
        }
    }

    /**
     * Adds the example checklist and opens it, or opens it if it's already
     * there, rather than adding another.
     */
    fun addExample() {
        accessStore("Couldn’t open the example checklist") {
            val id = repository.addExample(EXAMPLE_ASSET)
            _events.send(if (id != null) ChecklistListEvent.Open(id)
                else ChecklistListEvent.Message("Example checklist unavailable"))
        }
    }

    /** Saves the checklist chosen for it to the file the pilot picked, if any. */
    fun saveTo(uri: Uri?) {
        val id = savingId ?: return
        savingId = null
        uri ?: return
        accessStore("Couldn’t read the checklist") {
            val message = withContext(Dispatchers.IO) {
                val text = repository.text(id) ?: return@withContext "This checklist is no longer available"
                ChecklistFiles.write(getApplication(), uri, text).fold(
                    { "Checklist saved" }, { "Couldn’t save the checklist. Try another location" },
                )
            }
            _events.send(ChecklistListEvent.Message(message))
        }
    }

    fun share(checklist: ChecklistSummary) {
        accessStore("Couldn’t share the checklist") {
            val shared = withContext(Dispatchers.IO) {
                repository.text(checklist.id)?.let { ChecklistFiles.shareIntent(getApplication(), checklist.name, it) }
            }
            val event = shared?.fold(
                { ChecklistListEvent.Share(it) },
                {
                    val text = if (it is ActivityNotFoundException) "No app can share this file"
                        else "Couldn’t prepare the checklist. Check available storage"
                    ChecklistListEvent.Message(text)
                },
            ) ?: ChecklistListEvent.Message("This checklist is no longer available")
            _events.send(event)
        }
    }

    fun duplicate(checklist: ChecklistSummary) {
        accessStore("Couldn’t duplicate the checklist") {
            if (repository.duplicate(checklist.id) == null) {
                _events.send(ChecklistListEvent.Message("This checklist is no longer available"))
            }
            refresh()
        }
    }

    fun delete(checklist: ChecklistSummary) {
        accessStore("Couldn’t delete the checklist") {
            repository.delete(checklist.id)
            refresh()
        }
    }

    fun retry(id: Long) {
        accessStore("Couldn’t save checklist progress") {
            repository.retry(id)
            refresh()
        }
    }

    companion object {
        private const val PENDING_IMPORT = "pending_import"
        private const val SAVING_ID = "saving_id"
        const val EXAMPLE_ASSET = "checklists/example_c172s.checklist.txt"
    }
}
