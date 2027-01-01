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

/** A tab of the library: its code, as the books and the download server name it, and its title */
data class Category(val code: String, val title: String)

/** A publication in the library, as listed in a category */
data class Book(
    val category: String,
    /** Its file, which names it in the library and on the server */
    val name: String,
    val title: String,
    val edition: String,
    /** Who publishes it, or its number, such as FAA-H-8083-25C */
    val author: String,
    val size: Long,
    /** A new edition, which the list marks */
    val isNew: Boolean,
) {
    /** What names it across categories */
    val key get() = "$category/$name"
}

/**
 * Books one after another with the same title, such as a periodical's
 * issues, shown under that title once; or a book on its own.
 */
data class BookGroup(val title: String, val books: List<Book>) {
    val single get() = books.size == 1
}

/** Where a book is: in the library only, on its way, or downloaded */
sealed interface BookState {
    data object NotDownloaded : BookState
    /** Asked for, waiting its turn behind another download */
    data object Queued : BookState
    /** Downloading: [done] of [total] bytes, [total] 0 while unknown */
    data class Downloading(val done: Long, val total: Long) : BookState
    data class Downloaded(val path: String, val deletionError: BookProblem? = null) : BookState
    data class Failed(val problem: BookProblem) : BookState
}

enum class BookProblem(val message: String) {
    OFFLINE("Download needs an internet connection"),
    METERED("Mobile data is off for downloads"),
    STORAGE("Library storage unavailable"),
    TIMEOUT("Download timed out"),
    DOWNLOAD("Couldn’t download this book"),
    INVALID("Missing or unreadable PDF"),
    DELETE("Couldn’t delete this book"),
}

/** Only the latest tap can open a viewer. A result arriving after departure just updates the book. */
internal data class BookRequest(val book: Book, val path: String? = null)

internal fun BookRequest?.after(result: LibraryService.Result): BookRequest? = when {
    this == null || result.action != LibraryService.ACTION_GET_BOOK || result.key != book.key -> this
    result.pdfPath == null -> null
    else -> copy(path = result.pdfPath)
}

/** The file can disappear after the catalog check. Only offer a new download for that exact file. */
internal fun MutableMap<String, BookState>.markMissingBook(path: String): Boolean {
    val key = entries.firstOrNull { (it.value as? BookState.Downloaded)?.path == path }?.key ?: return false
    this[key] = BookState.Failed(BookProblem.INVALID)
    return true
}

/** A catalog check can finish after a tap. Only the requested transfer may finish that operation. */
internal fun BookState.after(result: LibraryService.Result): BookState {
    val path = result.pdfPath
    return when (result.action) {
        LibraryService.ACTION_DOWNLOAD_PROGRESS -> BookState.Downloading(result.done, result.total)
        LibraryService.ACTION_GET_BOOK -> if (path != null) BookState.Downloaded(path)
            else BookState.Failed(result.problem ?: BookProblem.DOWNLOAD)
        LibraryService.ACTION_DELETE_BOOK -> when {
            path != null -> BookState.Downloaded(path, BookProblem.DELETE)
            result.problem != null && this is BookState.Downloaded -> copy(deletionError = result.problem)
            else -> BookState.NotDownloaded
        }
        else -> when {
            this is BookState.Queued || this is BookState.Downloading -> this
            this is BookState.Downloaded && this.path == path -> this
            path != null -> BookState.Downloaded(path)
            this is BookState.Failed -> this
            else -> BookState.NotDownloaded
        }
    }
}

object LibraryList {
    /** Resolve the saved key against the current catalog, including its edition for grouped issues. */
    internal fun deletionTarget(groups: List<BookGroup>, key: String): Pair<Book, String>? {
        for (group in groups) {
            val book = group.books.firstOrNull { it.key == key } ?: continue
            val name = if (group.single || book.edition == book.title) book.title else "${book.title}, ${book.edition}"
            return book to name
        }
        return null
    }

    /** Groups books in order, those one after another with the same title together */
    fun groups(books: List<Book>): List<BookGroup> {
        val groups = ArrayList<BookGroup>()
        for (book in books) {
            val last = groups.lastOrNull()
            if (last != null && last.title == book.title) {
                groups[groups.size - 1] = last.copy(books = last.books + book)
            } else {
                groups += BookGroup(book.title, listOf(book))
            }
        }
        return groups
    }

    /**
     * A category's name as the database has it, in capitals, as a title:
     * RISK MANAGEMENT reads Risk Management; a short one such as PTS stays
     * as it is, as it's an abbreviation.
     */
    fun categoryTitle(name: String): String = name.trim().split(Regex("\\s+")).joinToString(" ") { word ->
        if (word.length <= 3) word else word.lowercase().replaceFirstChar { it.uppercaseChar() }
    }
}
