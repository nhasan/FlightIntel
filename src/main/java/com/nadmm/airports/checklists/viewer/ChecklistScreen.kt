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

package com.nadmm.airports.checklists.viewer

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.checklists.SectionKind
import com.nadmm.airports.checklists.StoredChecklist
import com.nadmm.airports.checklists.StoredSection
import com.nadmm.airports.ui.Feedback
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.screenInsets
import kotlinx.coroutines.launch

@Composable
internal fun ChecklistScreen(
    model: ChecklistViewModel, onBack: () -> Unit, onEdit: () -> Unit, modifier: Modifier = Modifier,
) {
    val feedback = rememberFeedback()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.refresh() }
    Scaffold(
        modifier = modifier, contentWindowInsets = screenInsets, snackbarHost = { FeedbackHost(feedback) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val checklist = model.checklist
            if (checklist == null) {
                ViewerBar(null, "", onBack, onEdit, null)
                Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    when {
                        model.missing -> InlineFeedback("This checklist is no longer available",
                            actionLabel = "Back", onAction = onBack)
                        model.readFailed -> InlineFeedback("Couldn’t read the checklist", onAction = model::refresh)
                        else -> CircularProgressIndicator()
                    }
                }
            } else {
                ChecklistReader(checklist, model, feedback, onBack, onEdit)
            }
        }
    }
}

/** The editor uses the same tabs, headings and item layout without any persistence callbacks. */
@Composable
internal fun ChecklistReader(
    checklist: StoredChecklist,
    model: ChecklistViewModel? = null,
    feedback: Feedback? = null,
    onBack: () -> Unit = {},
    onEdit: () -> Unit = {},
) {
    val groups = remember(checklist) { checklist.sections.groupBy { it.kind } }
    val kinds = SectionKind.entries.filter { it in groups }
    if (kinds.isEmpty()) {
        if (model != null) ViewerBar(checklist, "No sections", onBack, onEdit, null)
        InlineFeedback("This checklist has no sections.", Modifier.padding(horizontal = 16.dp))
        return
    }
    val states = kinds.associateWith { kind ->
        val sections = groups.getValue(kind)
        key(kind) {
            rememberSaveable(saver = ChecklistTabState.saver(kind, sections)) { ChecklistTabState(kind, sections) }
        }
    }
    var selected by rememberSaveable { mutableStateOf(kinds.first()) }
    val pager = key(kinds) { rememberPagerState(initialPage = kinds.indexOf(selected).coerceAtLeast(0)) { kinds.size } }
    val scope = rememberCoroutineScope()
    val current = kinds[pager.currentPage]
    LaunchedEffect(pager.settledPage, kinds) { selected = kinds[pager.settledPage] }
    val visible = groups.getValue(current)
    val done = visible.sumOf { it.checkedCount }
    val total = visible.sumOf { it.items.size }
    val editable = model != null && !model.loading && !model.readFailed
    val progress = when {
        total == 0 -> "No items"
        total == done && current == SectionKind.NORMAL -> "Normal complete · $done of $total"
        else -> "$done of $total checked"
    }
    if (model != null) {
        val canReset = editable && checklist.sections.any { it.checkedCount > 0 }
        ViewerBar(
            checklist, progress, onBack,
            onEdit = {
                model.undo?.let { model.finishUndo(it, restore = false) }
                onEdit()
            },
            onReset = if (!canReset) null else {
                {
                    val cleared = model.resetAll()
                    states.forEach { [kind, state] -> state.reset(cleared.getValue(kind)) }
                }
            },
        )
        val failed by model.failed.collectAsStateWithLifecycle()
        if (model.readFailed) {
            InlineFeedback("Couldn’t reload this checklist", Modifier.padding(horizontal = 16.dp), onAction = model::refresh)
        } else if (model.id in failed) {
            InlineFeedback("Progress couldn’t be saved", Modifier.padding(horizontal = 16.dp), onAction = model::retry)
        }
        val reset = model.undo
        LaunchedEffect(reset) {
            if (reset != null && feedback != null) {
                val restore = feedback.awaitUndo("Section reset")
                if (restore && model.undo === reset) {
                    states[reset.kind]?.restore(reset.position, groups.getValue(reset.kind))
                }
                model.finishUndo(reset, restore)
            }
        }
    } else {
        Text(checklist.name, style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }

    if (kinds.size > 1) {
        PrimaryTabRow(selectedTabIndex = pager.currentPage) {
            kinds.forEachIndexed { page, kind ->
                Tab(
                    selected = pager.currentPage == page,
                    onClick = { scope.launch { pager.animateScrollToPage(page) } },
                    text = { Text(kind.title) },
                )
            }
        }
    }
    if (total > 0 && model != null) {
        LinearProgressIndicator(progress = { done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
    }
    if (kinds.size == 1) {
        ChecklistTab(visible, current, states.getValue(current), model.takeIf { editable })
    } else {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { kinds[it] }) { page ->
            val kind = kinds[page]
            ChecklistTab(groups.getValue(kind), kind, states.getValue(kind), model.takeIf { editable })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewerBar(
    checklist: StoredChecklist?,
    progress: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onReset: (() -> Unit)?,
) {
    var menu by remember { mutableStateOf(false) }
    var info by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    TopAppBar(
        title = { Text(checklist?.name ?: "Checklist", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        subtitle = { Text(progress, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_outline_arrow_back_24), contentDescription = "Back")
            }
        },
        actions = {
            if (checklist != null) {
                IconButton(onClick = onEdit) {
                    Icon(painterResource(R.drawable.ic_outline_edit_24),
                        contentDescription = stringResource(R.string.checklist_edit))
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(painterResource(R.drawable.ic_outline_more_vert_24), contentDescription = "More options")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Checklist information") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_outline_info_24), null) },
                            onClick = { menu = false; info = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.checklist_reset_all)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_outline_restart_alt_24), null) },
                            enabled = onReset != null,
                            onClick = { menu = false; confirmReset = true },
                        )
                    }
                }
            }
        },
    )
    if (info && checklist != null) {
        AlertDialog(
            onDismissRequest = { info = false },
            title = { Text("Checklist information") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(checklist.name, style = MaterialTheme.typography.titleMedium)
                    if (checklist.note.isNotBlank()) Text(checklist.note)
                    Text(VERIFICATION)
                }
            },
            confirmButton = { TextButton(onClick = { info = false }) { Text("Close") } },
        )
    }
    if (confirmReset && onReset != null) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset entire checklist?") },
            text = { Text("This will uncheck every item in every section of this checklist.") },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; onReset() }) {
                    Text(stringResource(R.string.checklist_reset_all))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun ChecklistTab(
    sections: List<StoredSection>,
    kind: SectionKind,
    state: ChecklistTabState,
    model: ChecklistViewModel?,
) {
    val rows = remember(sections, state.expanded) { lines(sections, state.expanded) }
    val next = if (kind == SectionKind.NORMAL) sections.nextSection()?.items?.firstOrNull { !it.checked }?.id else null
    val list = state.list
    LaunchedEffect(state.followNext, rows, next) {
        if (!state.followNext) return@LaunchedEffect
        val index = rows.indexOfFirst { it is Line.Item && it.item.id == next }
        if (index >= 0) {
            // Wait for the new section to be laid out before checking the viewport.
            withFrameNanos {}
            val layout = list.layoutInfo
            val item = layout.visibleItemsInfo.firstOrNull { it.key == next }
            when {
                item == null -> list.scrollToItem((index - 1).coerceAtLeast(0))
                item.offset < layout.viewportStartOffset -> list.scrollToItem(index)
                item.offset + item.size > layout.viewportEndOffset ->
                    list.animateScrollBy((item.offset + item.size - layout.viewportEndOffset).toFloat())
            }
        }
        state.followNext = false
    }
    LazyColumn(
        state = list, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        items(rows, key = { it.key }) { row ->
            when (row) {
                is Line.Header -> {
                    val section = row.section
                    val open = section.id in state.expanded
                    SectionHeader(
                        section = section,
                        expanded = open,
                        onToggle = {
                            state.followNext = false
                            state.expanded = if (open) state.expanded - section.id else state.expanded + section.id
                        },
                        onReset = model?.let {
                            {
                                it.resetSection(section.id, kind, state.position())
                                state.expanded += section.id
                            }
                        },
                        modifier = Modifier.animateItem(),
                    )
                }
                is Line.Item -> ItemRow(
                    row, isNext = row.item.id == next,
                    onToggle = model?.let {
                        { checked ->
                            it.toggle(row.item.id, checked)
                            if (checked && row.item.id == next) {
                                val updated = it.checklist?.sections.orEmpty().filter { group -> group.kind == kind }
                                state.advance(updated, row.item.id)
                            }
                        }
                    },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        item(key = "verification") {
            Text(VERIFICATION, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp))
        }
    }
}

private const val VERIFICATION = "Verify every checklist against your aircraft’s POH or AFM."
