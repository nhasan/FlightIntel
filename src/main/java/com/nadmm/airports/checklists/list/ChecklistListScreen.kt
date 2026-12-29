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

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.checklists.ChecklistSummary
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.navigation.LocalDrawerOpen
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.ui.tryLaunch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChecklistListScreen(
    model: ChecklistListViewModel,
    onOpenDrawer: () -> Unit,
    onOpen: (Long) -> Unit,
    onNew: () -> Unit,
    onImport: () -> Unit,
    onEdit: (Long) -> Unit,
    onEditImported: (String) -> Boolean,
    onSaveToFile: (ChecklistSummary) -> Unit,
    onShare: (Intent) -> Unit,
) {
    val feedback = rememberFeedback()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val listState = rememberLazyListState()
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    val failed by model.repository.failed.collectAsStateWithLifecycle()
    val checklists = model.checklists
    val owner = LocalLifecycleOwner.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.refresh() }

    if (!LocalDrawerOpen.current) {
        LaunchedEffect(model, owner) {
            owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                launch {
                    model.pendingImport.filterNotNull().collect { draft ->
                        if (onEditImported(draft)) model.openedImport(draft)
                    }
                }
                model.events.collect { event ->
                    when (event) {
                        is ChecklistListEvent.Open -> onOpen(event.id)
                        is ChecklistListEvent.Share -> if (!tryLaunch { onShare(event.intent) }) {
                            feedback.show("No app can share this file")
                        }
                        is ChecklistListEvent.Message -> feedback.show(event.text)
                    }
                }
            }
        }
    }

    fun importFile() {
        if (!tryLaunch(onImport)) feedback.show("No file picker available")
    }

    Scaffold(
        contentWindowInsets = screenInsets,
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_navdrawer_checklists)) },
                subtitle = {
                    if (!checklists.isNullOrEmpty()) {
                        Text(if (checklists.size == 1) "1 checklist" else "${checklists.size} checklists")
                    }
                },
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
            if (!checklists.isNullOrEmpty() && !model.busy) {
                AddButton(expanded, onNew, ::importFile, model::addExample)
            }
        },
        snackbarHost = { FeedbackHost(feedback) },
    ) { padding ->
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
            Box(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                contentAlignment = Alignment.Center) {
                Surface(Modifier.widthIn(max = 480.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.large) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Add your first checklist", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Write one from your aircraft’s POH or AFM, or import a checklist text file.",
                            textAlign = TextAlign.Center,
                        )
                        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Button(onClick = onNew, enabled = !model.busy, modifier = Modifier.fillMaxWidth()) {
                            Text("New checklist")
                        }
                        OutlinedButton(onClick = ::importFile, enabled = !model.busy, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.checklist_import))
                        }
                        TextButton(onClick = model::addExample, enabled = !model.busy) {
                            Text(stringResource(R.string.checklist_example))
                        }
                    }
                }
            }
            return@Scaffold
        }
        if (model.busy) LinearProgressIndicator(Modifier.padding(padding).fillMaxWidth())
        LazyColumn(
            state = listState,
            modifier = Modifier.padding(padding),
            // Room at the bottom so the add button never covers the last checklist
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            if (model.readFailed) item(key = "read-error") { warning() }
            itemsIndexed(checklists, key = { _, it -> it.id }) { index, checklist ->
                ChecklistRow(
                    checklist, index, checklists.size,
                    enabled = !model.busy,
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
                    onDelete = { deleting = checklist.id },
                )
                if (checklist.id in failed) {
                    InlineFeedback("Progress couldn’t be saved", Modifier.padding(horizontal = 16.dp),
                        onAction = { model.retry(checklist.id) })
                }
            }
        }
    }

    checklists?.firstOrNull { it.id == deleting }?.let { checklist ->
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
    enabled: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onShare: () -> Unit,
    onSaveToFile: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    SegmentedListItem(
        enabled = enabled,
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
                if (checklist.normalCount > 0) {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Normal")
                        Text("${checklist.normalChecked} of ${checklist.normalCount}")
                    }
                    LinearProgressIndicator(
                        progress = { checklist.normalChecked.toFloat() / checklist.normalCount },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    )
                }
                val emergency = checklist.emergencySections
                if (emergency > 0) {
                    Text(if (emergency == 1) "1 emergency section" else "$emergency emergency sections")
                } else if (checklist.normalCount == 0) {
                    Text("No items")
                }
            }
        },
        trailingContent = {
            Box {
                IconButton(onClick = { menu = true }, enabled = enabled) {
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
