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
package com.nadmm.airports.wx

import android.content.Context
import android.content.Intent
import com.nadmm.airports.utils.ServiceStarter
import com.nadmm.airports.utils.UiUtils.showToast

class MetarService : NoaaService("metar", MetarRepository.maxAge) {

    override suspend fun onHandleIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action != ACTION_GET_METAR && action != ACTION_CACHE_METAR) return
        if (intent.getStringExtra(TYPE) != TYPE_TEXT) return
        val stationIds = intent.getStringArrayListExtra(STATION_IDS) ?: return
        val reports = MetarRepository.load(
            this, stationIds,
            force = intent.getBooleanExtra(FORCE_REFRESH, false),
            cacheOnly = action == ACTION_GET_METAR && intent.getBooleanExtra(CACHE_ONLY, false),
        )
        if (action == ACTION_CACHE_METAR) return
        if (reports.values.any { it.status == ReportStatus.FAILED }) {
            showToast(this, "Unable to fetch METAR")
        }
        for ([id, report] in reports) {
            // Airport Details uses the returned winds for runway calculations. Never send
            // a saved fallback to a screen that cannot identify it as such.
            val metar = report.metar?.takeUnless { report.saved } ?: Metar(stationId = id)
            Events.post(Result(action = action, type = TYPE_TEXT, result = metar))
        }
    }

    companion object {
        // Helper function to start the service
        fun startService(context: Context, stationId: String, force: Boolean, cacheOnly: Boolean = false) {
            val intent = Intent(context, MetarService::class.java).apply {
                action = ACTION_GET_METAR
                putExtra(STATION_IDS, arrayListOf(stationId))
                putExtra(TYPE, TYPE_TEXT)
                putExtra(FORCE_REFRESH, force)
                putExtra(CACHE_ONLY, cacheOnly)
            }
            ServiceStarter.start(context, intent)
        }
    }
}
