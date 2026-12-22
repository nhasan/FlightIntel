/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.aeronav

import android.content.Intent
import com.nadmm.airports.utils.UiUtils
import com.nadmm.airports.utils.downloadedPath

class DafdService : AeroNavService("dafd") {

    override suspend fun onHandleIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action != ACTION_GET_AFD && action != ACTION_CHECK_AFD) return
        val cycle = intent.getStringExtra(CYCLE_NAME) ?: return
        val name = intent.getStringExtra(PDF_NAME) ?: return
        val dir = getCycleDir(cycle)
        val path = if (action == ACTION_GET_AFD) {
            if (dir == null) UiUtils.showToast(this, "Chart Supplement storage is unavailable")
            downloadedPath(dir, name) { fetch("/afd/$cycle/$name", it) }
        } else {
            downloadedPath(dir, name)
        }
        Events.post(Result(action, path.orEmpty()))
    }

    data class Result(
        val action: String,
        val path: String
    )
}
