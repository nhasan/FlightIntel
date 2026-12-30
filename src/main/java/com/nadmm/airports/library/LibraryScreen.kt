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

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.CatalogUnavailable
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkNote
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.PdfViewer
import com.nadmm.airports.ui.navigation.LocalDrawerOpen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryScreen(
    model: LibraryViewModel, onOpenDrawer: () -> Unit, onSettings: () -> Unit, downloads: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val content = model.content
    val catalog = content as? LibraryCatalog
    val pages = rememberSaveableStateHolder()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val pager = catalog?.let {
        key(it.codes) { rememberPagerState(initialPage = it.page(selected)) { it.categories.size } }
    }
    if (pager != null) {
        LaunchedEffect(pager, pager.settledPage) { selected = catalog.codes[pager.settledPage] }
    }

    val drawer = LocalDrawerOpen.current
    LaunchedEffect(drawer) { if (drawer) model.dismissViewer() }
    val request = model.viewer
    PdfViewer(
        requested = request?.path?.takeUnless { drawer },
        consume = model::consumeViewer,
        onMissing = model::missingBook,
        onOpened = { request?.let { model.opened(it.book) } },
    )

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.title_navdrawer_library)) },
                    navigationIcon = {
                        IconButton(onClick = onOpenDrawer) {
                            Icon(painterResource(R.drawable.ic_outline_menu_24),
                                contentDescription = stringResource(R.string.drawer_open))
                        }
                    },
                )
                if (pager != null) {
                    PrimaryScrollableTabRow(
                        selectedTabIndex = pager.currentPage, edgePadding = 8.dp,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    ) {
                        catalog.categories.forEachIndexed { i, category ->
                            Tab(
                                selected = pager.currentPage == i,
                                onClick = { scope.launch { pager.animateScrollToPage(i) } },
                                text = { Text(category.title) },
                                selectedContentColor = MaterialTheme.colorScheme.primary,
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                content is LibraryIssue -> CatalogUnavailable(
                    if (content == LibraryIssue.EMPTY) "Library is empty" else "Library unavailable",
                    content.detail, model::refresh, downloads,
                )
                pager == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                else -> HorizontalPager(pager, key = { catalog.codes[it] }) { page ->
                    val code = catalog.codes[page]
                    pages.SaveableStateProvider(code) {
                        CategoryPage(model, catalog.books.getValue(code), onSettings)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryPage(model: LibraryViewModel, books: List<Book>, onSettings: () -> Unit) {
    val groups = remember(books) { LibraryList.groups(books) }
    LazyColumn(Modifier.fillMaxSize()) {
        if (model.network != DownloadNetwork.OK) {
            item(key = "network") {
                DownloadNetworkNote(
                    model.network,
                    offline = "No internet connection. Books on this device can still be read.",
                    metered = "Turn on “Use mobile data” to download books on this network.",
                    onSettings = onSettings,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        groups.forEach { group ->
            if (group.single) {
                val book = group.books.single()
                item(key = book.key) { BookRow(model, book, book.title, "${book.author} · ${book.edition}", onSettings) }
            } else {
                item(key = "group-${group.books.first().key}") {
                    Text(
                        group.title,
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                items(group.books, key = { it.key }) { book -> BookRow(model, book, book.edition, book.author, onSettings) }
            }
        }
        item(key = "footer") { DownloadedSummary(model, books) }
    }
}

/**
 * A book: [title], then [detail] and its size, or how much is downloaded;
 * at its end, what it is now: a download button, waiting, its progress, or
 * downloaded, with a button to delete it, which asks first.
 */
@Composable
private fun BookRow(
    model: LibraryViewModel, book: Book, title: String, detail: String, onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val state = model.state(book)
    var confirming by rememberSaveable(book.key) { mutableStateOf(false) }
    val problem = when (state) {
        is BookState.Failed -> state.problem
        is BookState.Downloaded -> state.deletionError
        else -> null
    }
    ListItem(
        onClick = { model.open(book) },
        supportingContent = {
            val size = when (state) {
                is BookState.Downloading -> if (state.total > 0) {
                    "${Formatter.formatShortFileSize(context, state.done)} of " +
                        Formatter.formatShortFileSize(context, state.total)
                } else "Downloading"
                BookState.Queued -> "Waiting to download"
                else -> Formatter.formatShortFileSize(context, book.size)
            }
            // Quieter than the title: smaller, and lighter
            Text(
                "$detail · $size",
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        },
        trailingContent = {
            when (state) {
                is BookState.Failed -> Unit
                BookState.NotDownloaded -> IconButton(onClick = { model.open(book) }) {
                    Icon(painterResource(R.drawable.ic_outline_download_24), contentDescription = "Download")
                }
                BookState.Queued -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                is BookState.Downloading -> if (state.total > 0) {
                    CircularProgressIndicator(
                        progress = { (state.done.toFloat() / state.total).coerceIn(0f, 1f) },
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 3.dp,
                    )
                } else {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                }
                is BookState.Downloaded -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(R.drawable.ic_outline_check_circle_24),
                        contentDescription = "On this device",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    IconButton(onClick = { confirming = true }) {
                        Icon(painterResource(R.drawable.ic_outline_delete_24), contentDescription = "Delete from this device")
                    }
                }
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, Modifier.weight(1f, fill = false), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (book.isNew) NewBadge()
        }
    }
    if (problem != null) {
        val settings = problem == BookProblem.METERED && model.network == DownloadNetwork.METERED
        val message = when {
            problem == BookProblem.METERED && !settings -> "Download paused"
            problem == BookProblem.OFFLINE && model.network == DownloadNetwork.OK -> "Download interrupted"
            else -> problem.message
        }
        InlineFeedback(
            message, Modifier.padding(start = 16.dp, end = 8.dp),
            color = if (settings) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            actionLabel = if (settings) "Settings" else "Retry",
        ) {
            when {
                settings -> onSettings()
                state is BookState.Downloaded -> confirming = true
                else -> model.open(book)
            }
        }
    }
    if (confirming && state is BookState.Downloaded) {
        val name = if (title == book.title) title else "${book.title}, $title"
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Delete $name?") },
            text = { Text("It will be deleted from this device. You can download it again.") },
            confirmButton = {
                TextButton(onClick = { confirming = false; model.delete(book) }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun NewBadge() {
    Surface(color = MaterialTheme.colorScheme.primary, shape = MaterialTheme.shapes.small) {
        Text(
            "New",
            Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** How many of the category's books are downloaded, and their size; or how to get one */
@Composable
private fun DownloadedSummary(model: LibraryViewModel, books: List<Book>) {
    val context = LocalContext.current
    val downloaded = books.filter { model.state(it) is BookState.Downloaded }
    val text = if (downloaded.isEmpty()) {
        "Tap a book to download and read it. Downloaded books can be read offline."
    } else {
        val count = if (downloaded.size == 1) "1 book" else "${downloaded.size} books"
        "On this device: $count, ${Formatter.formatShortFileSize(context, downloaded.sumOf { it.size })}"
    }
    Text(
        text,
        Modifier.fillMaxWidth().padding(16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
    )
}
