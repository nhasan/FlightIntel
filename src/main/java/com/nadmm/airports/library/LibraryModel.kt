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
    data class Downloaded(val path: String) : BookState
}

object LibraryList {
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
