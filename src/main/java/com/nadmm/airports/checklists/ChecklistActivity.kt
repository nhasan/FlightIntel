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
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.ui.FlightIntelTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A checklist, with a tab for its Normal sections and one for its Emergency
 * sections. Tapping an item checks it off or unchecks it; each section
 * shows its progress and a Reset button. On the Normal tab the next item to
 * do is highlighted and scrolled into view. The screen stays on meanwhile.
 */
class ChecklistActivity : ActivityBase() {
    private val model: ChecklistViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            FlightIntelTheme {
                ChecklistScreen(
                    model = model,
                    onBack = { onBackPressedDispatcher.onBackPressed() },
                    onEdit = {
                        // Editing can add or drop a tab, so this screen starts again after
                        startActivity(ChecklistEditActivity.editIntent(this, model.id, reopen = true))
                        finish()
                    },
                    onMissing = ::finish,
                )
            }
        }
    }

    companion object {
        const val EXTRA_ID = "checklist_id"

        fun newIntent(context: Context, id: Long): Intent =
            Intent(context, ChecklistActivity::class.java).putExtra(EXTRA_ID, id)
    }
}

class ChecklistViewModel(application: Application, saved: SavedStateHandle) : AndroidViewModel(application) {
    private val store = ChecklistStore(DatabaseManager.instance(application).userDataDb)

    val id: Long = saved[ChecklistActivity.EXTRA_ID] ?: -1L

    /** The checklist, or null until it's read. */
    var checklist by mutableStateOf<StoredChecklist?>(null)
        private set

    /** Set when there's no such checklist, as after it was deleted. */
    var missing by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { store.load(id) }
            checklist = loaded
            missing = loaded == null
        }
    }

    fun toggle(sectionId: Long, itemId: Long) {
        var checked = false
        update { s ->
            if (s.id != sectionId) s
            else s.copy(items = s.items.map {
                if (it.id != itemId) it else it.copy(checked = !it.checked).also { item -> checked = item.checked }
            })
        }
        viewModelScope.launch(Dispatchers.IO) { store.setChecked(itemId, checked) }
    }

    fun resetSection(sectionId: Long) {
        update { s -> if (s.id != sectionId) s else s.copy(items = s.items.map { it.copy(checked = false) }) }
        viewModelScope.launch(Dispatchers.IO) { store.resetSection(sectionId) }
    }

    fun resetAll() {
        update { s -> s.copy(items = s.items.map { it.copy(checked = false) }) }
        viewModelScope.launch(Dispatchers.IO) { store.resetAll(id) }
    }

    private fun update(change: (StoredSection) -> StoredSection) {
        checklist = checklist?.let { it.copy(sections = it.sections.map(change)) }
    }
}

/** A line of a checklist's tab: a section's heading, one of its items, or the footer. */
private sealed interface Line {
    val key: Any

    data class Header(val section: StoredSection) : Line {
        override val key get() = "section ${section.id}"
    }

    // index and count place the item in its section, to shape its corners
    data class Item(val sectionId: Long, val item: StoredItem, val index: Int, val count: Int) : Line {
        override val key get() = item.id
    }

    data object Footer : Line {
        override val key get() = "footer"
    }
}

@Composable
fun ChecklistScreen(model: ChecklistViewModel, onBack: () -> Unit, onEdit: () -> Unit, onMissing: () -> Unit) {
    ChecklistScreen(
        checklist = model.checklist,
        missing = model.missing,
        onToggle = model::toggle,
        onResetSection = model::resetSection,
        onResetAll = model::resetAll,
        onBack = onBack,
        onEdit = onEdit,
        onMissing = onMissing
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChecklistScreen(
    checklist: StoredChecklist?,
    missing: Boolean,
    onToggle: (Long, Long) -> Unit,
    onResetSection: (Long) -> Unit,
    onResetAll: () -> Unit,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onMissing: () -> Unit
) {
    if (missing) {
        LaunchedEffect(Unit) { onMissing() }
        return
    }
    val kinds = checklist?.let { c -> SectionKind.entries.filter { kind -> c.sections.any { it.kind == kind } } }
        ?: emptyList()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val pagerState = rememberPagerState { kinds.size }
    val scope = rememberCoroutineScope()
    var confirmResetAll by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(checklist?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    subtitle = { Text("Checklist") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.ic_outline_arrow_back_24), contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = onEdit, enabled = checklist != null) {
                            Icon(painterResource(R.drawable.ic_outline_edit_24),
                                contentDescription = stringResource(R.string.checklist_edit))
                        }
                        IconButton(onClick = { confirmResetAll = true }, enabled = checklist != null) {
                            Icon(painterResource(R.drawable.ic_outline_restart_alt_24),
                                contentDescription = stringResource(R.string.checklist_reset_all))
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
                if (kinds.isNotEmpty()) {
                    PrimaryTabRow(selectedTabIndex = pagerState.currentPage) {
                        kinds.forEachIndexed { page, kind ->
                            Tab(
                                selected = pagerState.currentPage == page,
                                onClick = { scope.launch { pagerState.animateScrollToPage(page) } },
                                text = { Text(kind.title) },
                                selectedContentColor = MaterialTheme.colorScheme.primary,
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (checklist == null) return@Scaffold
        HorizontalPager(pagerState, Modifier.padding(top = padding.calculateTopPadding())) { page ->
            ChecklistTab(checklist.sections.filter { it.kind == kinds[page] }, kinds[page], onToggle, onResetSection)
        }
    }

    if (confirmResetAll) {
        AlertDialog(
            onDismissRequest = { confirmResetAll = false },
            text = { Text("Uncheck every item in this checklist?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmResetAll = false
                    onResetAll()
                }) { Text(stringResource(R.string.checklist_reset_all)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetAll = false }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
}

/** One tab of a checklist: its sections, each a group of items, then a reminder. */
@Composable
private fun ChecklistTab(
    sections: List<StoredSection>,
    kind: SectionKind,
    onToggle: (Long, Long) -> Unit,
    onResetSection: (Long) -> Unit
) {
    // The sections collapsed to their headings, kept across a rotation. All
    // start collapsed but the first with items left to check, where the
    // pilot picks up
    var collapsed by rememberSaveable(stateSaver = CollapsedSaver) {
        val open = sections.firstOrNull { s -> s.items.any { !it.checked } }?.id
        mutableStateOf(sections.map { it.id }.toSet() - setOfNotNull(open))
    }
    val rows = lines(sections, collapsed)
    // The first unchecked item on the Normal tab, which is next to do
    val nextId = if (kind != SectionKind.NORMAL) null
        else sections.firstNotNullOfOrNull { s -> s.items.firstOrNull { !it.checked }?.id }
    val listState = rememberLazyListState()
    // Resolve the next item after the view model has supplied the updated sections.
    var changedSection by remember { mutableStateOf<Long?>(null) }
    var scrolled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(sections) {
        val changed = changedSection
        changedSection = null
        if (changed == null) {
            if (!scrolled) {
                scrolled = true
                scrollToNext(listState, rows, nextId)
            }
            return@LaunchedEffect
        }
        val next = nextId ?: return@LaunchedEffect
        val target = sections.first { section -> section.items.any { it.id == next } }
        val finished = sections.firstOrNull { it.id == changed && it.items.all { item -> item.checked } }
        collapsed = (collapsed + setOfNotNull(finished?.id)) - target.id
        scrollToNext(listState, lines(sections, collapsed), next)
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        items(rows, key = { it.key }) { row ->
            // Items slide in and out as their section expands and collapses
            val animate = Modifier.animateItem()
            when (row) {
                is Line.Header -> SectionHeader(
                    row.section,
                    expanded = row.section.id !in collapsed,
                    onToggle = {
                        val id = row.section.id
                        collapsed = if (id in collapsed) collapsed - id else collapsed + id
                    },
                    onReset = {
                        changedSection = row.section.id
                        onResetSection(row.section.id)
                    },
                    modifier = animate,
                )
                is Line.Item -> ItemRow(row, isNext = row.item.id == nextId, modifier = animate, onToggle = {
                    changedSection = row.sectionId.takeUnless { row.item.checked }
                    onToggle(row.sectionId, row.item.id)
                })
                Line.Footer -> Text(
                    "Verify every checklist against your aircraft's POH or AFM.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = animate.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp),
                )
            }
        }
    }
}

/** A tab's lines: each section's heading, and its items unless it's [collapsed], then the footer. */
private fun lines(sections: List<StoredSection>, collapsed: Set<Long>): List<Line> = buildList {
    for (section in sections) {
        add(Line.Header(section))
        if (section.id in collapsed) continue
        section.items.forEachIndexed { i, item -> add(Line.Item(section.id, item, i, section.items.size)) }
    }
    add(Line.Footer)
}

private val CollapsedSaver = listSaver<Set<Long>, Long>(save = { it.toList() }, restore = { it.toSet() })

/** Scrolls [next] near the top, leaving the item before it, or its section's heading, in view. */
private suspend fun scrollToNext(listState: LazyListState, rows: List<Line>, next: Long?) {
    next ?: return
    val position = rows.indexOfFirst { it is Line.Item && it.item.id == next }
    if (position < 0) return
    listState.animateScrollToItem(maxOf(0, position - 1))
}

/**
 * A section's heading: its name, its progress and, once begun, Reset.
 * Tapping it collapses the section to just the heading, or expands it.
 */
@Composable
private fun SectionHeader(
    section: StoredSection,
    expanded: Boolean,
    onToggle: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val done = section.checkedCount
    val total = section.items.size
    // The chevron points down while collapsed, and turns to point up when expanded
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .clip(MaterialTheme.shapes.large)
            .clickable(
                onClickLabel = if (expanded) "Collapse" else "Expand",
                role = Role.Button,
                onClick = onToggle,
            )
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, end = 4.dp),
    ) {
        Text(
            section.name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Text(
            when {
                total == 0 -> ""
                done == total -> "Done"
                else -> "$done of $total"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
        if (done > 0) {
            TextButton(onClick = onReset, modifier = Modifier.padding(start = 4.dp)) {
                Text(stringResource(R.string.reset))
            }
        }
        Icon(
            painterResource(R.drawable.ic_outline_expand_more_24),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, end = 8.dp).rotate(rotation),
        )
    }
}

/** An item: its check box, what to check, and what it should be. */
@Composable
private fun ItemRow(row: Line.Item, isNext: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val stored = row.item
    val item = stored.item
    val colors = MaterialTheme.colorScheme
    // The next item to do stands out from the rest of its section. A checked
    // item keeps its section's look: it fades, rather than standing out too.
    val container = if (isNext) colors.secondaryContainer else colors.surfaceContainerHigh
    val shapes = ListItemDefaults.segmentedShapes(row.index, row.count)
    val done = Modifier.alpha(if (stored.checked) 0.5f else 1f)
    val strike = TextStyle(textDecoration = if (stored.checked) TextDecoration.LineThrough else null)
    SegmentedListItem(
        checked = stored.checked,
        onCheckedChange = { onToggle() },
        shapes = shapes.copy(selectedShape = shapes.shape),
        colors = ListItemDefaults.segmentedColors(
            containerColor = container,
            selectedContainerColor = container,
            contentColor = colors.onSurface,
            selectedContentColor = colors.onSurface,
            trailingContentColor = colors.onSurface,
            selectedTrailingContentColor = colors.onSurface,
        ),
        modifier = modifier.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        leadingContent = { Checkbox(checked = stored.checked, onCheckedChange = null) },
        trailingContent = if (item.response.isEmpty()) null else {
            {
                Text(
                    item.response,
                    style = MaterialTheme.typography.bodyLarge.merge(strike),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    modifier = done.widthIn(max = 200.dp),
                )
            }
        },
    ) {
        Text(
            item.challenge,
            style = MaterialTheme.typography.bodyLarge.merge(strike),
            fontWeight = if (item.memory) FontWeight.Bold else FontWeight.Normal,
            modifier = done.then(
                if (item.memory) Modifier.semantics { contentDescription = "${item.challenge}, memory item" }
                else Modifier),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ChecklistScreenPreview() {
    FlightIntelTheme {
        ChecklistScreen(
            checklist = StoredChecklist(
                id = 1L,
                name = "Cessna 172S Skyhawk SP",
                note = "Standard procedures",
                sections = listOf(
                    StoredSection(
                        id = 1L,
                        kind = SectionKind.NORMAL,
                        name = "Preflight Inspection",
                        items = listOf(
                            StoredItem(id = 1L, item = ChecklistItem("Pitot Tube Cover", "REMOVE", false), checked = true),
                            StoredItem(id = 2L, item = ChecklistItem("Pilot's Operating Handbook", "ACCESSIBLE", false), checked = false),
                            StoredItem(id = 3L, item = ChecklistItem("Parking Brake", "SET", false), checked = false)
                        )
                    ),
                    StoredSection(
                        id = 2L,
                        kind = SectionKind.EMERGENCY,
                        name = "Engine Failure During Flight",
                        items = listOf(
                            StoredItem(id = 4L, item = ChecklistItem("Airspeed", "68 KIAS", true), checked = false),
                            StoredItem(id = 5L, item = ChecklistItem("Fuel Shutoff Valve", "ON (push full in)", true), checked = false),
                            StoredItem(id = 6L, item = ChecklistItem("Fuel Selector Valve", "BOTH", true), checked = false)
                        )
                    )
                )
            ),
            missing = false,
            onToggle = { _, _ -> },
            onResetSection = {},
            onResetAll = {},
            onBack = {},
            onEdit = {},
            onMissing = {}
        )
    }
}
