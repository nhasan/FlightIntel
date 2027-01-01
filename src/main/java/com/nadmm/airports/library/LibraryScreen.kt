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

package com.nadmm.airports.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.nadmm.airports.R
import com.nadmm.airports.ui.CatalogUnavailable
import com.nadmm.airports.ui.PdfViewer
import com.nadmm.airports.ui.SearchInputField
import com.nadmm.airports.ui.SearchLayout
import com.nadmm.airports.ui.SingleChoiceMenuItems
import com.nadmm.airports.ui.ToolbarNavigationIcon
import com.nadmm.airports.ui.TooltipIconButton
import com.nadmm.airports.ui.navigation.LocalDrawerOpen
import com.nadmm.airports.ui.rememberSearchField
import com.nadmm.airports.ui.screenLayout
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryScreen(
    model: LibraryViewModel, onOpenDrawer: () -> Unit, onSettings: () -> Unit, downloads: () -> Unit,
) {
    val content = model.content
    val catalog = content as? LibraryCatalog
    val pages = rememberSaveableStateHolder()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val pager = catalog?.let {
        key(it.codes) { rememberPagerState(initialPage = it.initialPage(selected)) { it.pages.size } }
    }
    if (pager != null) {
        LaunchedEffect(pager, pager.settledPage) { selected = catalog.pages[pager.settledPage].code }
    }

    val drawer = LocalDrawerOpen.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val search = rememberSearchField()
    val searching = search.open && catalog != null
    LaunchedEffect(drawer) { if (drawer) model.dismissViewer() }
    val request = model.viewer
    PdfViewer(
        requested = request?.path?.takeUnless { drawer },
        consume = model::consumeViewer,
        // A missing file leaves On device immediately, so the viewer must explain why it disappeared.
        onMissing = { path -> model.missingBook(path) && (searching || pager?.currentPage != 0) },
        onOpened = { request?.let { model.opened(it.book) } },
    )

    var showKeyboard by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    fun closeSearch() {
        focus.clearFocus()
        search.close()
    }
    BackHandler(searching && !drawer && lifecycle == Lifecycle.State.RESUMED, onBack = ::closeSearch)
    Scaffold(
        modifier = Modifier.imePadding(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            if (!searching) {
                TopAppBar(
                    title = { Text(stringResource(R.string.title_navdrawer_library)) },
                    navigationIcon = { ToolbarNavigationIcon(drawer = true, onClick = onOpenDrawer) },
                    actions = {
                        if (catalog != null) {
                            TooltipIconButton(R.drawable.ic_outline_search_24, "Search library") {
                                showKeyboard = true
                                search.open()
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        val body = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
        when {
            content is LibraryIssue -> Box(body) {
                CatalogUnavailable(
                    if (content == LibraryIssue.EMPTY) "Library is empty" else "Library unavailable",
                    content.detail, model::refresh, downloads,
                )
            }
            pager == null -> Box(body, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            searching -> SearchLayout(
                body, splitWhenShort = true,
                controls = {
                    SearchInputField(
                        search.field, "Search library", ::closeSearch, showKeyboard, { showKeyboard = it },
                        voice = null, submit = { focus.clearFocus() },
                    )
                },
            ) {
                val books = remember(catalog, search.query) { catalog.find(search.query.orEmpty()) }
                BookPage(model, catalog, books, onSettings, search = search)
            }
            else -> LibraryBrowser(model, catalog, pager, pages, onSettings, body)
        }
    }
}

@Composable
private fun LibraryBrowser(
    model: LibraryViewModel, catalog: LibraryCatalog, pager: PagerState, pages: SaveableStateHolder,
    onSettings: () -> Unit, modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    val saved by remember(model, catalog) {
        derivedStateOf { catalog.allBooks.filter { model.state(it) is BookState.Downloaded } }
    }
    val select: (Int) -> Unit = { index -> scope.launch { pager.animateScrollToPage(index) } }
    BoxWithConstraints(modifier) {
        val sideBySide = screenLayout.isTablet && screenLayout.fitsTwoColumns(maxWidth, minWidth = 700.dp)
        val categoryWidth = (maxWidth * 0.3f).coerceIn(224.dp, 300.dp)
        Column {
            if (!sideBySide) {
                CategoryTabs(catalog, saved.size, pager.currentPage, select)
            }
            Row(Modifier.fillMaxSize()) {
                if (sideBySide) {
                    CategoryPane(catalog, saved.size, pager.currentPage, select, Modifier.width(categoryWidth))
                    VerticalDivider()
                }
                HorizontalPager(pager, Modifier.weight(1f), key = { catalog.pages[it].code }) { page ->
                    val category = catalog.pages[page]
                    pages.SaveableStateProvider(category.code) {
                        val books = if (category == OnDevice) saved else catalog.books.getValue(category.code)
                        BookPage(model, catalog, books, onSettings, category = category)
                    }
                }
            }
        }
    }
}

private fun LibraryCatalog.count(category: Category, savedCount: Int) =
    if (category == OnDevice) savedCount else books.getValue(category.code).size

@Composable
private fun CategoryTabs(catalog: LibraryCatalog, savedCount: Int, current: Int, select: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        PrimaryScrollableTabRow(
            selectedTabIndex = current, modifier = Modifier.weight(1f), edgePadding = 8.dp, divider = {},
        ) {
            catalog.pages.forEachIndexed { index, category ->
                Tab(
                    selected = current == index, onClick = { select(index) }, text = { Text(category.title) },
                    selectedContentColor = colors.primary, unselectedContentColor = colors.onSurfaceVariant,
                )
            }
        }
        Box {
            TooltipIconButton(R.drawable.ic_outline_expand_more_24, "All categories") { expanded = true }
            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                SingleChoiceMenuItems(
                    catalog.pages, isSelected = { it == catalog.pages[current] },
                    label = { "${it.title} (${catalog.count(it, savedCount)})" },
                ) {
                    expanded = false
                    select(catalog.pages.indexOf(it))
                }
            }
        }
    }
    HorizontalDivider()
}

@Composable
private fun CategoryPane(
    catalog: LibraryCatalog, savedCount: Int, current: Int, select: (Int) -> Unit, modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val requester = remember { BringIntoViewRequester() }
    Column(modifier.verticalScroll(rememberScrollState()).selectableGroup().padding(8.dp)) {
        catalog.pages.forEachIndexed { index, category ->
            val active = index == current
            val tab = Modifier.clip(MaterialTheme.shapes.medium)
            Tab(
                selected = active,
                onClick = { select(index) },
                modifier = if (active) tab.background(colors.primaryContainer).bringIntoViewRequester(requester) else tab,
                selectedContentColor = colors.onPrimaryContainer,
                unselectedContentColor = colors.onSurface,
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(category.title, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.titleMedium)
                    Text(catalog.count(category, savedCount).toString(), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (category == OnDevice) HorizontalDivider(Modifier.padding(vertical = 8.dp))
        }
    }
    LaunchedEffect(current) { requester.bringIntoView() }
}
