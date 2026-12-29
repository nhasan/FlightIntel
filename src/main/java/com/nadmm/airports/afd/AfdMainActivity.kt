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

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.ui.FlightIntelTheme

class AfdMainActivity : ActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val start = if (intent.getBooleanExtra(SEARCH, false)) AirportRoute.Search else AirportRoute.Home
        setContent { FlightIntelTheme { AirportHost(start) } }
    }

    companion object {
        private const val SEARCH = "airport_search"

        /** The VFR and IFR chart viewer remains directly beneath Search in the task. */
        internal fun search(context: Context) = Intent(context, AfdMainActivity::class.java).putExtra(SEARCH, true)
    }
}
