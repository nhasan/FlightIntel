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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch

/**
 * The library: a tab for each category, its books listed with where each
 * is, downloaded or not, to read, download or delete.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    model: LibraryViewModel,
    onOpenDrawer: () -> Unit,
    onRead: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState { model.categories.size }

    LaunchedEffect(model) {
        model.events.collect { event ->
            when (event) {
                is LibraryEvent.Open -> onRead(event.path)
                is LibraryEvent.Message -> {
                    val result = snackbar.showSnackbar(
                        event.text,
                        actionLabel = if (event.toSettings) "Settings" else null,
                        duration = if (event.toSettings) SnackbarDuration.Long else SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) onSettings()
                }
            }
        }
    }

    Scaffold(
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
                if (model.categories.isNotEmpty()) {
                    PrimaryScrollableTabRow(selectedTabIndex = pager.currentPage, edgePadding = 8.dp) {
                        model.categories.forEachIndexed { i, category ->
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
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when {
            !model.loaded -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            model.categories.isEmpty() -> Note(
                "The library isn't on this device yet. Install it from the Downloads screen.",
                Modifier.padding(padding),
            )
            else -> HorizontalPager(pager, Modifier.padding(padding)) { page ->
                CategoryPage(model, model.categories[page], onSettings)
            }
        }
    }
}

/** A category's books, grouped, after a note when they can't be downloaded now */
@Composable
private fun CategoryPage(model: LibraryViewModel, category: Category, onSettings: () -> Unit) {
    val books = model.books[category.code].orEmpty()
    val groups = remember(books) { LibraryList.groups(books) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            .asPaddingValues(),
    ) {
        if (model.network != LibraryNetwork.OK) {
            item(key = "network") { NetworkNote(model.network, onSettings) }
        }
        groups.forEach { group ->
            if (group.single) {
                val book = group.books.single()
                item(key = book.key) { BookRow(model, book, book.title, "${book.author} · ${book.edition}") }
            } else {
                item(key = "group-${group.books.first().key}") {
                    Text(
                        group.title,
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                items(group.books, key = { it.key }) { book -> BookRow(model, book, book.edition, book.author) }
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
private fun BookRow(model: LibraryViewModel, book: Book, title: String, detail: String) {
    val context = LocalContext.current
    val state = model.state(book)
    ListItem(
        modifier = Modifier.clickable { model.open(book) },
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, Modifier.weight(1f, fill = false), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (book.isNew) NewBadge()
            }
        },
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
                    // An issue is named with its periodical: Callback, Issue 562 (Nov 2026)
                    val name = if (title == book.title) title else "${book.title}, $title"
                    DeleteButton(name, onDelete = { model.delete(book) })
                }
            }
        },
    )
}

/** Deletes a book's download, once the pilot says so */
@Composable
private fun DeleteButton(name: String, onDelete: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    IconButton(onClick = { confirming = true }) {
        Icon(painterResource(R.drawable.ic_outline_delete_24), contentDescription = "Delete from this device")
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Delete $name?") },
            text = { Text("It will be deleted from this device. You can download it again.") },
            confirmButton = {
                TextButton(onClick = { confirming = false; onDelete() }) { Text("Delete") }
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

/** Why books can't be downloaded now, shown only then */
@Composable
private fun NetworkNote(network: LibraryNetwork, onSettings: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_outline_error_outline_24), contentDescription = null)
            Text(
                when (network) {
                    LibraryNetwork.OFFLINE -> "No internet connection. Books on this device can still be read."
                    else -> "On mobile data, books download only if Use mobile data freely is on."
                },
                Modifier.weight(1f).padding(horizontal = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (network == LibraryNetwork.METERED) TextButton(onClick = onSettings) { Text("Settings") }
        }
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

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}
