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
package com.nadmm.airports.afd

import android.app.SearchManager
import android.content.Context
import android.content.res.ColorStateList
import android.database.Cursor
import android.graphics.Rect
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.SearchView
import androidx.cursoradapter.widget.ResourceCursorAdapter
import com.google.android.material.color.MaterialColors
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import com.nadmm.airports.R
import com.nadmm.airports.providers.AirportsProvider

/**
 * The search box's suggestions, drawn as the airport list draws airports:
 * the name with the code at the right, and the city below. Recent searches
 * have a history icon, and end with a row to clear them.
 *
 * The search box itself still opens what's picked, from the same columns.
 */
class SearchSuggestionsAdapter(context: Context) :
    ResourceCursorAdapter(context, R.layout.search_suggestion_item, null, 0) {

    override fun runQueryOnBackgroundThread(constraint: CharSequence?): Cursor? =
        mContext.contentResolver.query(
            AirportsProvider.SUGGEST_URI.buildUpon().appendQueryParameter("limit", LIMIT).build(),
            null, " ?", arrayOf(constraint?.toString() ?: ""), null
        )

    override fun bindView(view: View, context: Context, cursor: Cursor) {
        val icon = view.findViewById<ImageView>(R.id.suggestion_icon)
        val title = view.findViewById<TextView>(R.id.suggestion_title)
        val code = view.findViewById<TextView>(R.id.suggestion_code)
        val detail = view.findViewById<TextView>(R.id.suggestion_detail)

        title.text = cursor.string(AirportsProvider.SUGGEST_COLUMN_NAME)
            ?: cursor.string(SearchManager.SUGGEST_COLUMN_TEXT_1)
        code.text = cursor.string(AirportsProvider.SUGGEST_COLUMN_CODE)
        code.visibility = if (code.text.isNullOrEmpty()) View.GONE else View.VISIBLE
        detail.text = cursor.string(SearchManager.SUGGEST_COLUMN_TEXT_2)
        detail.visibility = if (detail.text.isNullOrEmpty()) View.GONE else View.VISIBLE

        val isClear = cursor.string(SearchManager.SUGGEST_COLUMN_INTENT_ACTION) == RecentSearches.ACTION_CLEAR
        // The style's own color, as in the airport list, kept as rows are reused;
        // the clear row in the theme's primary color, as an action
        val styleColors = title.getTag(R.id.suggestion_title) as? ColorStateList
            ?: title.textColors.also { title.setTag(R.id.suggestion_title, it) }
        if (isClear) {
            title.setTextColor(MaterialColors.getColor(title, androidx.appcompat.R.attr.colorPrimary))
        } else {
            title.setTextColor(styleColors)
        }
        val iconRes = cursor.string(SearchManager.SUGGEST_COLUMN_ICON_1)?.toIntOrNull()
        icon.visibility = when {
            iconRes != null -> View.VISIBLE.also { icon.setImageResource(iconRes) }
            // Under the recent searches' icons, so its text lines up with theirs
            isClear -> View.INVISIBLE
            else -> View.GONE
        }
    }

    // What the search box shows for a suggestion moved to with the keys
    override fun convertToString(cursor: Cursor?): CharSequence =
        cursor?.string(SearchManager.SUGGEST_COLUMN_QUERY)
            ?: cursor?.string(SearchManager.SUGGEST_COLUMN_TEXT_1) ?: ""

    private fun Cursor.string(column: String): String? =
        getColumnIndex(column).takeIf { it >= 0 }?.let { getString(it) }

    companion object {
        private const val LIMIT = "50"

        /** The suggestions' widest, in dp, in landscape and on tablets */
        private const val MAX_WIDTH = 480

        /** Between the suggestions and the window's edges, in dp */
        private const val MARGIN = 8

        private fun View.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

        /**
         * The suggestions' background: a raised surface with rounded corners
         * and an outline. No padding: the list sizes itself to the room below
         * the box but adds a background's padding on top, and a list taller
         * than the room is moved up over the box.
         */
        private fun card(view: View) =
            MaterialShapeDrawable(
                ShapeAppearanceModel.builder().setAllCornerSizes(view.dp(12).toFloat()).build()
            ).apply {
                fillColor = ColorStateList.valueOf(
                    MaterialColors.getColor(view, com.google.android.material.R.attr.colorSurfaceContainerHigh)
                )
                setStroke(
                    view.dp(1).toFloat(),
                    MaterialColors.getColor(view, com.google.android.material.R.attr.colorOutlineVariant)
                )
            }

        /**
         * Gives [searchView] these suggestions, on a card across its window, and
         * clears the recent searches
         * where they're shown when that row is picked.
         */
        fun attach(searchView: SearchView) {
            val adapter = SearchSuggestionsAdapter(searchView.context)
            searchView.suggestionsAdapter = adapter
            val box = searchView.findViewById<SearchView.SearchAutoComplete>(androidx.appcompat.R.id.search_src_text)

            searchView.setOnSuggestionListener(object : SearchView.OnSuggestionListener {
                override fun onSuggestionSelect(position: Int) = false

                override fun onSuggestionClick(position: Int): Boolean {
                    val cursor = adapter.cursor ?: return false
                    if (!cursor.moveToPosition(position)
                        || cursor.string(SearchManager.SUGGEST_COLUMN_INTENT_ACTION) != RecentSearches.ACTION_CLEAR) {
                        return false
                    }
                    RecentSearches.clear(searchView.context)
                    // Nothing is left to show
                    box.dismissDropDown()
                    adapter.changeCursor(null)
                    return true
                }

                private fun Cursor.string(column: String): String? =
                    getColumnIndex(column).takeIf { it >= 0 }?.let { getString(it) }
            })

            // A card over the screen, not the screen's own background, which
            // the list behind it would seem to continue
            box.setDropDownBackgroundDrawable(card(box))
            box.dropDownVerticalOffset = box.dp(4)

            // The list stays anchored to the search box, as the search view
            // places it, but spans the window less a margin, up to MAX_WIDTH
            // in landscape and on tablets, starting where the box does and
            // kept inside the window. The search view fits the list to the
            // box whenever the box is laid out; this runs after.
            val frame = searchView.findViewById<View>(androidx.appcompat.R.id.search_edit_frame)
            val location = IntArray(2)
            fun widen() {
                val window = box.rootView.width.takeIf { it > 0 } ?: return
                val margin = box.dp(MARGIN)
                val width = minOf(window - 2 * margin, box.dp(MAX_WIDTH))
                frame.getLocationInWindow(location)
                val left = location[0].coerceIn(margin, window - margin - width)
                box.dropDownWidth = width
                box.dropDownHorizontalOffset = left - location[0]
            }
            frame?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> widen() }

            // The list is sized to the room below the box when it opens, often
            // before the keyboard is up; once the keyboard takes that room, a
            // list left as it was is moved up over the box. Measure it again
            // whenever the room the keyboard leaves changes.
            val visible = Rect()
            var visibleBottom = -1
            box.viewTreeObserver.addOnGlobalLayoutListener {
                box.getWindowVisibleDisplayFrame(visible)
                if (visible.bottom != visibleBottom) {
                    visibleBottom = visible.bottom
                    if (box.isPopupShowing) box.showDropDown()
                }
            }
        }
    }
}
