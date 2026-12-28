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
import android.content.ActivityNotFoundException
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.ui.navigation.setDrawerContent
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.tryLaunch
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Checklists screen in the drawer: the pilot's checklists, by name.
 * Tapping one opens it; its menu button, or a long press, offers editing,
 * duplicating, sharing, saving to a file and deleting it. The add button
 * types a new one, imports one from a file or adds the example.
 */
class ChecklistsActivity : ActivityBase() {
    private val model: ChecklistListViewModel by viewModels()

    private val importFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { model.import(it) }
    }

    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        model.saveTo(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setDrawerContent(DrawerDestination.CHECKLISTS) { openDrawer ->
            ChecklistListScreen(
                model = model,
                onOpenDrawer = openDrawer,
                onOpen = { startActivity(ChecklistActivity.newIntent(this, it)) },
                onNew = { startActivity(ChecklistEditActivity.newIntent(this)) },
                onImport = { importFile.launch(arrayOf("text/*", "application/octet-stream")) },
                onEdit = { startActivity(ChecklistEditActivity.editIntent(this, it)) },
                onEditImported = { startActivity(ChecklistEditActivity.importIntent(this, it)) },
                onSaveToFile = { checklist ->
                    model.savingId = checklist.id
                    saveFile.launch(ChecklistFiles.fileName(checklist.name))
                },
                onShare = { startActivity(it) },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        // A checklist may have been added, edited or checked off meanwhile
        model.refresh()
    }
}

/** What the list screen does that it can't do itself, or says to the pilot. */
sealed interface ChecklistListEvent {
    data class Open(val id: Long) : ChecklistListEvent
    data class EditImported(val text: String) : ChecklistListEvent
    data class Share(val intent: Intent) : ChecklistListEvent
    data class Message(val text: String) : ChecklistListEvent
}

class ChecklistListViewModel(application: Application, private val saved: SavedStateHandle) :
    AndroidViewModel(application) {

    private val store = ChecklistStore(DatabaseManager.instance(application).userDataDb)

    /** The checklists, or null until they're read. */
    var checklists by mutableStateOf<List<ChecklistSummary>?>(null)
        private set

    var readFailed by mutableStateOf(false)
        private set

    private val _events = Channel<ChecklistListEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    // The checklist whose text is being saved to a file the pilot picks,
    // kept while the picker shows, which can outlast this process
    var savingId: Long?
        get() = saved[SAVING_ID]
        set(value) { saved[SAVING_ID] = value }

    private fun accessStore(error: String, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (_: SQLiteException) {
                _events.send(ChecklistListEvent.Message(error))
            } catch (_: IOException) {
                _events.send(ChecklistListEvent.Message(error))
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                checklists = withContext(Dispatchers.IO) { store.list() }
                readFailed = false
            } catch (_: SQLiteException) {
                readFailed = true
            }
        }
    }

    /** Opens the editor with the file's text, to check and save it. */
    fun import(uri: Uri) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ChecklistFiles.read(getApplication(), uri) }
                .onSuccess { _events.send(ChecklistListEvent.EditImported(it)) }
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
            val id = withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                val text = app.assets.open(EXAMPLE_ASSET).bufferedReader().use { it.readText() }
                val example = ChecklistFormat.parse(text).checklist ?: return@withContext null
                store.list().firstOrNull { it.name == example.name }?.id ?: store.save(null, example)
            }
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
                val text = store.text(id) ?: return@withContext "This checklist is no longer available"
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
                store.text(checklist.id)?.let { ChecklistFiles.shareIntent(getApplication(), checklist.name, it) }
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
            withContext(Dispatchers.IO) { store.duplicate(checklist.id) }
            refresh()
        }
    }

    fun delete(checklist: ChecklistSummary) {
        accessStore("Couldn’t delete the checklist") {
            withContext(Dispatchers.IO) { store.delete(checklist.id) }
            refresh()
        }
    }

    companion object {
        private const val SAVING_ID = "saving_id"
        const val EXAMPLE_ASSET = "checklists/example_c172s.checklist.txt"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChecklistListScreen(
    model: ChecklistListViewModel,
    onOpenDrawer: () -> Unit,
    onOpen: (Long) -> Unit,
    onNew: () -> Unit,
    onImport: () -> Unit,
    onEdit: (Long) -> Unit,
    onEditImported: (String) -> Unit,
    onSaveToFile: (ChecklistSummary) -> Unit,
    onShare: (Intent) -> Unit,
) {
    val feedback = rememberFeedback()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val listState = rememberLazyListState()
    var deleting by remember { mutableStateOf<ChecklistSummary?>(null) }

    LaunchedEffect(model) {
        model.events.collect { event ->
            when (event) {
                is ChecklistListEvent.Open -> onOpen(event.id)
                is ChecklistListEvent.EditImported -> onEditImported(event.text)
                is ChecklistListEvent.Share -> if (!tryLaunch { onShare(event.intent) }) {
                    feedback.show("No app can share this file")
                }
                is ChecklistListEvent.Message -> feedback.show(event.text)
            }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_navdrawer_checklists)) },
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(painterResource(R.drawable.ic_outline_menu_24),
                            contentDescription = stringResource(R.string.drawer_open))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            // Shrinks to its icon while the list scrolls down, out of the way
            val expanded = !listState.canScrollBackward || listState.lastScrolledBackward
            AddButton(expanded, onNew, onImport = {
                if (!tryLaunch(onImport)) feedback.show("No file picker available")
            }, onExample = model::addExample)
        },
        snackbarHost = { FeedbackHost(feedback) },
    ) { padding ->
        val checklists = model.checklists
        val warning = @Composable {
            InlineFeedback(
                "Couldn’t read the checklists", Modifier.padding(start = 16.dp, end = 8.dp),
                onAction = model::refresh,
            )
        }
        if (checklists.isNullOrEmpty()) {
            if (model.readFailed || checklists == null) {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    if (model.readFailed) warning() else CircularProgressIndicator()
                }
                return@Scaffold
            }
            Box(Modifier.fillMaxSize().padding(padding).padding(16.dp), contentAlignment = Alignment.Center) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.large) {
                    Text(
                        "Add a checklist for your aircraft: type it in from its POH, " +
                            "import one from a file, or start from the example.",
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            return@Scaffold
        }
        LazyColumn(
            state = listState,
            // Room at the bottom so the add button never covers the last checklist
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            if (model.readFailed) item(key = "read-error") { warning() }
            itemsIndexed(checklists, key = { _, it -> it.id }) { index, checklist ->
                ChecklistRow(
                    checklist, index, checklists.size,
                    onOpen = { onOpen(checklist.id) },
                    onEdit = { onEdit(checklist.id) },
                    onDuplicate = { model.duplicate(checklist) },
                    onShare = { model.share(checklist) },
                    onSaveToFile = {
                        if (!tryLaunch { onSaveToFile(checklist) }) {
                            model.savingId = null
                            feedback.show("No file picker available")
                        }
                    },
                    onDelete = { deleting = checklist },
                )
            }
        }
    }

    deleting?.let { checklist ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete checklist") },
            text = { Text("Delete \"${checklist.name}\"? This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    model.delete(checklist)
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
}

/** Adds a checklist: typed in, from a file, or the example. */
@Composable
private fun AddButton(expanded: Boolean, onNew: () -> Unit, onImport: () -> Unit, onExample: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        ExtendedFloatingActionButton(
            text = { Text(stringResource(R.string.checklist_add)) },
            // The button's label, as it hides its text from TalkBack, being
            // only the icon while shrunk
            icon = {
                Icon(painterResource(R.drawable.ic_outline_add_24),
                    contentDescription = stringResource(R.string.checklist_add))
            },
            onClick = { menu = true },
            expanded = expanded,
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.checklist_new)) },
                onClick = { menu = false; onNew() })
            DropdownMenuItem(text = { Text(stringResource(R.string.checklist_import)) },
                onClick = { menu = false; onImport() })
            DropdownMenuItem(text = { Text(stringResource(R.string.checklist_example)) },
                onClick = { menu = false; onExample() })
        }
    }
}

/** A checklist: its name, note and progress, and a button for what to do with it. */
@Composable
private fun ChecklistRow(
    checklist: ChecklistSummary,
    index: Int,
    count: Int,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onShare: () -> Unit,
    onSaveToFile: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    SegmentedListItem(
        onClick = onOpen,
        onLongClick = { menu = true },
        onLongClickLabel = "More options",
        // Round the first and last of the group's corners
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.padding(horizontal = 16.dp),
        supportingContent = {
            Column {
                if (checklist.note.isNotBlank()) {
                    Text(checklist.note, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(when {
                    checklist.itemCount == 0 -> "No items"
                    checklist.checkedCount == 0 -> items(checklist.itemCount)
                    else -> "${checklist.checkedCount} of ${items(checklist.itemCount)} checked"
                })
            }
        },
        trailingContent = {
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(painterResource(R.drawable.ic_outline_more_vert_24),
                        contentDescription = "More options for ${checklist.name}")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.checklist_edit)) },
                        onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.checklist_duplicate)) },
                        onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.checklist_share)) },
                        onClick = { menu = false; onShare() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.checklist_save_to_file)) },
                        onClick = { menu = false; onSaveToFile() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.delete)) },
                        onClick = { menu = false; onDelete() })
                }
            }
        },
    ) {
        Text(checklist.name)
    }
}

private fun items(count: Int) = if (count == 1) "1 item" else "$count items"
