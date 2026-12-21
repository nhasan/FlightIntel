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
package com.nadmm.airports.afd

import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.viewModels
import androidx.fragment.app.activityViewModels
import com.nadmm.airports.FragmentActivityBase
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.ui.composeView

class SearchActivity : FragmentActivityBase() {
    private val model: AirportsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(savedInstanceState == null)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(true)
    }

    private fun handleIntent(remember: Boolean) {
        if (Intent.ACTION_SEARCH == intent.action) {
            val query = intent.getStringExtra(SearchManager.QUERY).orEmpty().trim()
            if (remember) RecentSearches.addQuery(this, query)
            setActionBarTitle("Search results", query)
            addFragment(SearchFragment::class.java, null)
            model.searchFor(query)
        } else if (Intent.ACTION_VIEW == intent.action) {
            // User clicked on a suggestion
            intent.extras?.getString(SearchManager.EXTRA_DATA_KEY)?.let { siteNumber ->
                rememberAirport(siteNumber)
                val apt = Intent(this, AirportActivity::class.java)
                    .putExtra(Airports.SITE_NUMBER, siteNumber)
                startActivity(apt)
            }
            finish()
        }
    }

    /** Adds the airport picked from the suggestions to the recent searches, as they showed it. */
    private fun rememberAirport(siteNumber: String) {
        val db = DatabaseManager.instance(this).getDatabase(DatabaseManager.DB_FADDS) ?: return
        db.query(Airports.TABLE_NAME,
            arrayOf(Airports.FAA_CODE, Airports.ICAO_CODE, Airports.FACILITY_NAME,
                Airports.ASSOC_CITY, Airports.ASSOC_STATE),
            "${Airports.SITE_NUMBER}=?", arrayOf(siteNumber), null, null, null
        ).use { c ->
            if (!c.moveToFirst()) return
            val code = c.getString(1)?.takeIf { it.isNotBlank() } ?: c.getString(0)
            RecentSearches.addAirport(this, siteNumber, code, c.getString(2),
                "${c.getString(3)}, ${c.getString(4)}")
        }
    }

    class SearchFragment : FragmentBase() {
        private val model: AirportsViewModel by activityViewModels()

        override fun onCreateView(
            inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
        ) = composeView {
            AirportLists(model, ::openAirport, singlePage = model.search)
        }
    }

    override val showsSearch = true
}
