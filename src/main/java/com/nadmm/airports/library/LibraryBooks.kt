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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.data.formatBytes
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkNote
import com.nadmm.airports.ui.EmptyResultActions
import com.nadmm.airports.ui.EmptyStatePage
import com.nadmm.airports.ui.FlightIntelConfirmationDialog
import com.nadmm.airports.ui.FlightIntelEmptyState
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.SearchFieldState
import com.nadmm.airports.ui.TextBadge
import com.nadmm.airports.ui.TooltipIconButton
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.ui.screenContentPadding
import com.nadmm.airports.ui.screenLayout

@Composable
internal fun BookPage(
    model: LibraryViewModel, catalog: LibraryCatalog, books: List<Book>, onSettings: () -> Unit,
    category: Category? = null, search: SearchFieldState? = null,
) {
    val grid = rememberLazyGridState()
    search?.OnQueryChange { grid.requestScrollToItem(0) }
    val groups = remember(books) { LibraryList.groups(books) }
    // A shorter viewport can dispose the row while its confirmation is still open.
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingAll by rememberSaveable { mutableStateOf<List<String>?>(null) }
    if (books.isEmpty()) {
        EmptyStatePage {
            if (search == null) {
                FlightIntelEmptyState(
                    "Download a book from any category, then tap the saved book to read it offline.",
                    title = "No books on this device", icon = R.drawable.ic_outline_local_library_24,
                )
            } else {
                FlightIntelEmptyState("No matching books", icon = R.drawable.ic_outline_search_24) {
                    EmptyResultActions(clearSearch = search.field::clearText)
                }
            }
        }
    } else BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = screenLayout.fitsTwoColumns(maxWidth, minWidth = if (screenLayout.isTablet) 800.dp else 680.dp)
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (wide) 2 else 1), state = grid,
            contentPadding = screenContentPadding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (model.network != DownloadNetwork.OK && category != OnDevice) {
                item("network", span = { GridItemSpan(maxLineSpan) }) {
                    DownloadNetworkNote(
                        model.network,
                        offline = "No internet connection. Books on this device can still be read.",
                        metered = "Turn on “Use mobile data” to download books on this network.",
                        onSettings = onSettings,
                    )
                }
            }
            item("summary", span = { GridItemSpan(maxLineSpan) }) {
                BookSummary(model, books, category) { deletingAll = books.map(Book::key) }
            }
            var previous: String? = null
            for (group in groups) {
                val first = group.books.first()
                if ((category == null || category == OnDevice) && previous != first.category) {
                    val section = catalog.categories.first { it.code == first.category }
                    item("section-${section.code}", span = { GridItemSpan(maxLineSpan) }) {
                        BookHeading(section.title)
                    }
                }
                previous = first.category
                val grouped = category != OnDevice && !group.single
                if (grouped) {
                    item("group-${first.key}", span = { GridItemSpan(maxLineSpan) }) {
                        BookHeading(group.title)
                    }
                }
                items(group.books, key = Book::key) { book ->
                    BookCard(model, book, grouped, onSettings) { deleting = book.key }
                }
            }
        }
    }

    deletingAll?.let { keys ->
        val copies = catalog.confirmedCopies(keys, model::state)
        if (copies.isNotEmpty()) {
            val size = savedSize(copies.map { model.state(it) as BookState.Downloaded })
            val amount = bookCount(copies.size) + (size?.let { " ($it)" } ?: "")
            FlightIntelConfirmationDialog(
                title = "Delete all saved books?",
                message = "Remove $amount from this device? You can download them again.",
                confirmLabel = "Delete all",
                destructive = true,
                onConfirm = {
                    deletingAll = null
                    model.delete(copies)
                },
                onDismiss = { deletingAll = null },
            )
        }
    }
    val [book, name] = LibraryList.deletionTarget(catalog.groups, deleting ?: return) ?: return
    if (model.state(book) is BookState.Downloaded) {
        FlightIntelConfirmationDialog(
            title = "Delete $name?",
            message = "It will be deleted from this device. You can download it again.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                deleting = null
                model.delete(listOf(book))
            },
            onDismiss = { deleting = null },
        )
    }
}

private fun bookCount(count: Int) = if (count == 1) "1 book" else "$count books"

@Composable
private fun savedSize(saved: List<BookState.Downloaded>): String? =
    if (saved.isEmpty() || saved.any { it.bytes <= 0 }) null else formatBytes(saved.sumOf { it.bytes })

@Composable
private fun BookSummary(model: LibraryViewModel, books: List<Book>, category: Category?, deleteAll: () -> Unit) {
    val count = bookCount(books.size)
    val saved = books.mapNotNull { model.state(it) as? BookState.Downloaded }
    val size = savedSize(saved)
    val title = if (screenLayout.isTablet && category != null) "${category.title} · $count" else count
    val detail = when {
        category == null && saved.isEmpty() -> "All categories"
        saved.isEmpty() -> "Tap a book to save it for offline reading"
        size == null -> "${saved.size} saved"
        category == OnDevice -> "$size of storage used"
        else -> "${saved.size} saved · $size of storage used"
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(
            Modifier.weight(1f).padding(end = 8.dp), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically, maxItemsInEachRow = if (category == OnDevice) 1 else 2,
        ) {
            Text(title, Modifier.padding(end = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (category == OnDevice) {
            TextButton(
                onClick = deleteAll, enabled = saved.none { it.deleting },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Delete all") }
        }
    }
}

@Composable
private fun BookHeading(title: String) {
    Text(
        title, Modifier.padding(top = 4.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun BookCard(
    model: LibraryViewModel, book: Book, grouped: Boolean, onSettings: () -> Unit, onDelete: () -> Unit,
) {
    val state = model.state(book)
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val download = {
        focus.clearFocus()
        model.download(book)
    }
    val action = when (state) {
        is BookState.Downloaded -> if (state.deleting) null else "Read"
        is BookState.Failed -> "Retry download"
        BookState.NotDownloaded -> "Download"
        else -> null
    }
    Card(colors = facilityCardColors()) {
        ListItem(
            onClick = {
                if (state is BookState.Downloaded) {
                    focus.clearFocus()
                    model.open(book)
                } else download()
            },
            enabled = action != null,
            modifier = Modifier.semantics {
                role = Role.Button
                if (action != null) onClick(label = "$action ${book.label}", action = null)
            },
            shapes = ListItemDefaults.shapes(shape = MaterialTheme.shapes.medium),
            colors = ListItemDefaults.colors(
                containerColor = Color.Transparent,
                trailingContentColor = if (state is BookState.Downloaded) colors.onSurfaceVariant else colors.primary,
            ),
            contentPadding = PaddingValues(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            supportingContent = { BookDetails(book, state, grouped) },
            trailingContent = {
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 48.dp) {
                    BookAction(state, book.label, save = download, onDelete = onDelete)
                }
            },
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (grouped) book.edition else book.title, style = MaterialTheme.typography.titleMedium)
                if (book.isNew) TextBadge("New", colors.primary, colors.onPrimary, style = MaterialTheme.typography.labelSmall)
                if (state is BookState.Downloaded) {
                    TextBadge("Saved", colors.primaryContainer, colors.onPrimaryContainer, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        val problem = when (state) {
            is BookState.Failed -> state.problem
            is BookState.Downloaded -> state.deletionError
            else -> null
        }
        if (problem != null) {
            val settings = problem == BookProblem.METERED && model.network == DownloadNetwork.METERED
            val message = when {
                problem == BookProblem.METERED && !settings -> "Download paused"
                problem == BookProblem.OFFLINE && model.network == DownloadNetwork.OK -> "Download interrupted"
                else -> problem.message
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            InlineFeedback(
                message, Modifier.padding(start = 16.dp, end = 8.dp),
                color = if (settings) colors.onSurfaceVariant else colors.error,
                actionLabel = if (settings) "Settings" else "Retry",
            ) {
                when {
                    settings -> onSettings()
                    state is BookState.Downloaded -> onDelete()
                    else -> download()
                }
            }
        }
    }
}

@Composable
private fun BookDetails(book: Book, state: BookState, grouped: Boolean) {
    val status = when (state) {
        is BookState.Downloading -> if (state.total > 0) {
            "${formatBytes(state.done)} of ${formatBytes(state.total)}"
        } else "Downloading"
        BookState.Queued -> "Waiting to download"
        is BookState.Downloaded -> when {
            state.deleting -> "Deleting…"
            state.bytes > 0 -> formatBytes(state.bytes)
            else -> "On device"
        }
        else -> if (book.size > 0) "${formatBytes(book.size)} download" else "Download"
    }
    Text(
        listOf(book.detail(grouped), status).filter(String::isNotBlank).joinToString(" · "),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun BookAction(state: BookState, name: String, save: () -> Unit, onDelete: () -> Unit) {
    when (state) {
        is BookState.Failed -> Unit
        BookState.NotDownloaded -> TooltipIconButton(R.drawable.ic_outline_download_24, "Download $name", onClick = save)
        is BookState.Downloaded -> if (!state.deleting) TooltipIconButton(
            R.drawable.ic_outline_delete_24, "Delete $name from this device", onClick = onDelete,
        )
        else -> {
            val size = Modifier.padding(horizontal = 12.dp).size(24.dp)
            if (state is BookState.Downloading && state.total > 0) {
                CircularProgressIndicator(
                    progress = { (state.done.toFloat() / state.total).coerceIn(0f, 1f) }, modifier = size, strokeWidth = 3.dp,
                )
            } else CircularProgressIndicator(size, strokeWidth = 3.dp)
        }
    }
}
