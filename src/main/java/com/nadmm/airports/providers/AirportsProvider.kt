/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.providers

import android.app.SearchManager
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.UriMatcher
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteQueryBuilder
import android.net.Uri
import android.provider.BaseColumns
import androidx.core.net.toUri
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportsCursorHelper.query
import com.nadmm.airports.afd.RecentSearches
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports

class AirportsProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        return true
    }

    override fun getType(uri: Uri): String {
        return when (sUriMatcher.match(uri)) {
            SEARCH_AIRPORTS -> DIR_MIME_TYPE
            GET_AIRPORT -> ITEM_MIME_TYPE
            SEARCH_SUGGEST -> SearchManager.SUGGEST_MIME_TYPE
            else -> throw IllegalArgumentException("Unknown Uri $uri")
        }
    }

    override fun query(
        uri: Uri, projection: Array<String>?, selection: String?,
        selectionArgs: Array<String>?, sortOrder: String?
    ): Cursor? {
        requireNotNull(selectionArgs) { "selectionArgs must be provided for the Uri: $uri" }
        val query = selectionArgs[0].uppercase().trim()
        return when (sUriMatcher.match(uri)) {
            SEARCH_SUGGEST -> when {
                // An empty box offers the recent searches; airports are
                // suggested once enough is typed to narrow them down
                query.isEmpty() -> recentSearches()
                query.length < SUGGEST_MIN_CHARS -> MatrixCursor(mRecentColumns, 0)
                else -> suggestAirports(uri, query)
            }
            SEARCH_AIRPORTS -> searchAirports(uri, query)
            else -> throw IllegalArgumentException("Unknown Uri $uri")
        }
    }

    /**
     * The recent searches, newest first: searched text searches again, an
     * airport opens. Then, when there are any, a row to clear them.
     */
    private fun recentSearches(): Cursor {
        val cursor = MatrixCursor(mRecentColumns)
        val icon = R.drawable.ic_outline_history_24.toString()
        val entries = RecentSearches.get(requireContext())
        entries.forEachIndexed { i, entry ->
            if (entry.isAirport) {
                val title = entry.code?.let { "$it - ${entry.text}" } ?: entry.text
                cursor.addRow(arrayOf<Any?>(i, title, entry.detail, icon,
                    Intent.ACTION_VIEW, entry.siteNumber, null, entry.code, entry.text))
            } else {
                cursor.addRow(arrayOf<Any?>(i, entry.text, null, icon,
                    Intent.ACTION_SEARCH, null, entry.text, null, entry.text))
            }
        }
        if (entries.isNotEmpty()) {
            val clear = requireContext().getString(R.string.clear_recent_searches)
            cursor.addRow(arrayOf<Any?>(entries.size, clear, null, null,
                RecentSearches.ACTION_CLEAR, null, null, null, clear))
        }
        return cursor
    }

    /**
     * Airports whose FAA or ICAO code starts with [query], or whose name has
     * it, or whose city starts with it: an exact code first, then codes that
     * start with it, then the rest by name.
     */
    private fun suggestAirports(uri: Uri, query: String): Cursor? {
        val dbManager = DatabaseManager.instance(requireContext())
        val db = dbManager.getDatabase(DatabaseManager.DB_FADDS) ?: return null
        val selection = (Airports.FAA_CODE + " LIKE ? OR "
                + Airports.ICAO_CODE + " LIKE ? OR "
                + Airports.FACILITY_NAME + " LIKE ? OR "
                + Airports.ASSOC_CITY + " LIKE ?")
        val sortOrder = ("CASE WHEN " + Airports.FAA_CODE + "=? OR " + Airports.ICAO_CODE + "=? THEN 0 "
                + "WHEN " + Airports.FAA_CODE + " LIKE ? OR " + Airports.ICAO_CODE + " LIKE ? THEN 1 "
                + "ELSE 2 END, " + SearchManager.SUGGEST_COLUMN_TEXT_1 + " ASC")
        // The sort order's arguments follow the selection's, as it comes after
        val selectionArgs = arrayOf("$query%", "$query%", "%$query%", "$query%",
            query, query, "$query%", "$query%")
        val limit = uri.getQueryParameter("limit")
        val builder = SQLiteQueryBuilder()
        builder.tables = Airports.TABLE_NAME
        builder.projectionMap = mSuggestionColumnMap
        return builder.query(
            db, mSuggestionColumns, selection, selectionArgs,
            null, null, sortOrder, limit
        )
    }

    private fun searchAirports(uri: Uri, query: String): Cursor? {
        val selection = ("(" + Airports.FAA_CODE + "=? OR "
                + Airports.ICAO_CODE + "=? OR "
                + Airports.FACILITY_NAME + " LIKE ? ) OR "
                + Airports.ASSOC_CITY + " LIKE ?")
        val selectionArgs = arrayOf(query, query, "%$query%", "%$query%")
        val limit = uri.getQueryParameter("limit")
        val dbManager = DatabaseManager.instance(requireContext())
        val db = dbManager.getDatabase(DatabaseManager.DB_FADDS) ?: return null
        return query(
            db, selection, selectionArgs,
            null, null, Airports.FACILITY_NAME + " ASC", limit
        )
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        throw UnsupportedOperationException()
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int {
        throw UnsupportedOperationException()
    }

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<String>?
    ): Int {
        throw UnsupportedOperationException()
    }

    companion object {
        private const val AUTHORITY = "com.nadmm.airports.providers.AirportsProvider"
        val CONTENT_URI: Uri = "content://$AUTHORITY/airport".toUri()

        // MIME types used for searching airports or looking up a single airport
        const val DIR_MIME_TYPE = (ContentResolver.CURSOR_DIR_BASE_TYPE
                + "/vnd.nadmm.airports")
        const val ITEM_MIME_TYPE = (ContentResolver.CURSOR_ITEM_BASE_TYPE
                + "/vnd.nadmm.airport")
        private const val SEARCH_AIRPORTS = 0
        private const val GET_AIRPORT = 1
        private const val SEARCH_SUGGEST = 2
        /** How much must be typed before airports are suggested. */
        const val SUGGEST_MIN_CHARS = 3
        /** The suggestions, as the search box asks for them */
        val SUGGEST_URI: Uri = "content://$AUTHORITY/${SearchManager.SUGGEST_URI_PATH_QUERY}".toUri()
        // A suggestion's airport code and name, apart, to show as the airport list does
        const val SUGGEST_COLUMN_CODE = "flightintel_code"
        const val SUGGEST_COLUMN_NAME = "flightintel_name"
        // An airport's ICAO code, or its FAA code without one
        private const val AIRPORT_CODE =
            "IFNULL(NULLIF(" + Airports.ICAO_CODE + ", ''), " + Airports.FAA_CODE + ")"
        private val sUriMatcher = buildUriMatcher()
        private val mSuggestionColumnMap = buildSuggestionMap()
        private val mRecentColumns = arrayOf(
            BaseColumns._ID,
            SearchManager.SUGGEST_COLUMN_TEXT_1,
            SearchManager.SUGGEST_COLUMN_TEXT_2,
            SearchManager.SUGGEST_COLUMN_ICON_1,
            SearchManager.SUGGEST_COLUMN_INTENT_ACTION,
            SearchManager.SUGGEST_COLUMN_INTENT_EXTRA_DATA,
            SearchManager.SUGGEST_COLUMN_QUERY,
            SUGGEST_COLUMN_CODE,
            SUGGEST_COLUMN_NAME
        )
        private val mSuggestionColumns = arrayOf(
            BaseColumns._ID,
            SearchManager.SUGGEST_COLUMN_TEXT_1,
            SearchManager.SUGGEST_COLUMN_TEXT_2,
            SearchManager.SUGGEST_COLUMN_INTENT_EXTRA_DATA,
            SUGGEST_COLUMN_CODE,
            SUGGEST_COLUMN_NAME
        )

        private fun buildUriMatcher(): UriMatcher {
            val matcher = UriMatcher(UriMatcher.NO_MATCH)

            // URIs to get the airport information
            matcher.addURI(AUTHORITY, "airport", SEARCH_AIRPORTS)
            matcher.addURI(AUTHORITY, "airport/*", GET_AIRPORT)

            // URIs to get the search suggestions
            matcher.addURI(AUTHORITY, SearchManager.SUGGEST_URI_PATH_QUERY, SEARCH_SUGGEST)
            matcher.addURI(AUTHORITY, SearchManager.SUGGEST_URI_PATH_QUERY + "/*", SEARCH_SUGGEST)
            return matcher
        }

        private fun buildSuggestionMap(): HashMap<String, String> {
            val map = HashMap<String, String>()
            map[BaseColumns._ID] = BaseColumns._ID
            map[SearchManager.SUGGEST_COLUMN_TEXT_1] =
                (AIRPORT_CODE + " ||' - '||" + Airports.FACILITY_NAME
                        + " AS " + SearchManager.SUGGEST_COLUMN_TEXT_1)
            map[SUGGEST_COLUMN_CODE] = "$AIRPORT_CODE AS $SUGGEST_COLUMN_CODE"
            map[SUGGEST_COLUMN_NAME] = Airports.FACILITY_NAME + " AS " + SUGGEST_COLUMN_NAME
            map[SearchManager.SUGGEST_COLUMN_TEXT_2] =
                (Airports.ASSOC_CITY + "||', '||" + Airports.ASSOC_STATE
                        + " AS " + SearchManager.SUGGEST_COLUMN_TEXT_2)
            map[SearchManager.SUGGEST_COLUMN_INTENT_EXTRA_DATA] =
                Airports.SITE_NUMBER + " AS " + SearchManager.SUGGEST_COLUMN_INTENT_EXTRA_DATA
            return map
        }
    }
}