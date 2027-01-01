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

import android.database.sqlite.SQLiteException
import android.provider.BaseColumns
import com.nadmm.airports.aeronav.isFileName
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.BookCategories
import com.nadmm.airports.data.DatabaseManager.Library
import com.nadmm.airports.data.DatabaseType
import com.nadmm.airports.utils.forEach

internal sealed interface LibraryContent

// Category codes are file names, so this page key cannot collide with a published category.
internal val OnDevice = Category("/saved", "On device")

internal enum class LibraryIssue(val detail: String) : LibraryContent {
    MISSING("Install Documents Library from Downloads to browse publications."),
    UNREADABLE("Couldn’t read Documents Library. Retry or check the database in Downloads."),
    EMPTY("This edition has no publications. Check Downloads for an update."),
}

/** Publish categories and their books together. A replacement may reorder tabs or remove a title. */
internal class LibraryCatalog(
    val revision: Long, val categories: List<Category>, val books: Map<String, List<Book>>,
) : LibraryContent {
    val codes = categories.map { it.code }
    val pages = listOf(OnDevice) + categories
    val allBooks = categories.flatMap { books.getValue(it.code) }
    val keys = allBooks.mapTo(mutableSetOf(), Book::key)
    val groups = LibraryList.groups(allBooks)

    fun page(code: String?) = codes.indexOf(code).coerceAtLeast(0)

    fun initialPage(code: String?) = if (code == OnDevice.code) 0 else page(code) + 1

    /** Only include saved copies listed when the prompt opened, even if more downloads finish. */
    fun confirmedCopies(keys: List<String>, state: (Book) -> BookState): List<Book> {
        val confirmed = keys.toSet()
        return allBooks.filter { it.key in confirmed && (state(it) as? BookState.Downloaded)?.deleting == false }
    }

    private val searchIndex = categories.flatMap { category ->
        books.getValue(category.code).map { book ->
            "${category.title} ${book.title} ${book.edition} ${book.author}".lowercase()
        }
    }

    /** Match terms in any order, including parts of a publication number. */
    fun find(query: String): List<Book> {
        val terms = query.trim().lowercase().split(Regex("\\s+"))
        return allBooks.filterIndexed { index, _ -> terms.all { it in searchIndex[index] } }
    }
}

internal fun libraryContent(revision: Long, categories: List<Category>, books: List<Book>): LibraryContent {
    if (categories.any { !it.code.isFileName() } || books.any { !it.name.isFileName() }) return LibraryIssue.UNREADABLE
    val grouped = books.distinctBy { it.key }.groupBy { it.category }
    val tabs = categories.distinctBy { it.code }.filter { it.code in grouped }
    if (tabs.isEmpty()) return LibraryIssue.EMPTY
    return LibraryCatalog(revision, tabs, tabs.associate { it.code to grouped.getValue(it.code) })
}

internal fun DatabaseManager.libraryContent(): LibraryContent = try {
    readLibrary()
} catch (_: SQLiteException) {
    LibraryIssue.UNREADABLE
} catch (_: IllegalStateException) {
    // A repair can close an old cursor during this read.
    LibraryIssue.UNREADABLE
} catch (_: SecurityException) {
    LibraryIssue.UNREADABLE
}

private fun DatabaseManager.readLibrary(): LibraryContent {
    val [db, revision] = catalogDatabase(DatabaseType.LIBRARY) ?: return when {
        databaseDirectory == null || installedFiles().any { it.type == DatabaseType.LIBRARY } -> LibraryIssue.UNREADABLE
        else -> LibraryIssue.MISSING
    }
    val categories = buildList {
        db.query(
            BookCategories.TABLE_NAME, arrayOf(BookCategories.CATEGORY_CODE, BookCategories.CATEGORY_NAME),
            null, null, null, null, BaseColumns._ID,
        ).use { cursor ->
            cursor.forEach {
                add(Category(cursor.getString(0).orEmpty(), LibraryList.categoryTitle(cursor.getString(1).orEmpty())))
            }
        }
    }
    val books = buildList {
        db.query(
            Library.TABLE_NAME,
            arrayOf(Library.CATEGORY_CODE, Library.BOOK_NAME, Library.BOOK_DESC, Library.EDITION,
                Library.AUTHOR, Library.DOWNLOAD_SIZE, Library.FLAG),
            null, null, null, null, BaseColumns._ID,
        ).use { cursor ->
            cursor.forEach {
                add(Book(cursor.getString(0).orEmpty(), cursor.getString(1).orEmpty(), cursor.getString(2).orEmpty(),
                    cursor.getString(3).orEmpty(), cursor.getString(4).orEmpty(), cursor.getLong(5),
                    isNew = cursor.getString(6) == "N"))
            }
        }
    }
    return libraryContent(revision, categories, books)
}
