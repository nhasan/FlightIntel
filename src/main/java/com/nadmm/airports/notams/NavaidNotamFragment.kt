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
package com.nadmm.airports.notams

import android.os.Bundle
import android.view.View
import com.nadmm.airports.data.DatabaseManager.Nav1

/** A location can have an airport, a radio aid and a test facility with the same identifier. */
class NavaidNotamFragment : NotamFragmentBase() {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val args = arguments ?: return
        val id = args.getString(Nav1.NAVAID_ID) ?: return
        val type = args.getString(Nav1.NAVAID_TYPE).orEmpty()
        showNotams(NotamTarget(id, args.getString(Nav1.NAVAID_NAME), type), zone = null)
    }
}
