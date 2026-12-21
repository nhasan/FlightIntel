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
package com.nadmm.airports.wx

import android.content.Context
import android.content.Intent
import android.location.Location
import android.text.format.DateUtils.HOUR_IN_MILLIS
import android.util.Log
import androidx.core.content.IntentCompat
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.ServiceStarter
import com.nadmm.airports.utils.UiUtils.showToast
import java.io.File

class PirepService : NoaaService("pirep", CACHE_MAX_AGE) {

    override suspend fun onHandleIntent(intent: Intent?) {
        intent?.let {
            val action = intent.action

            if (action == ACTION_GET_PIREP) {
                val type = intent.getStringExtra(TYPE)
                if (type == TYPE_TEXT) {
                    getPirepText(intent)
                }
            }
        }
    }

    private suspend fun getPirepText(intent: Intent) {
        // Get request parameters
        val location = IntentCompat.getParcelableExtra(intent, LOCATION, Location::class.java) ?: return
        val stationId = intent.getStringExtra(STATION_ID) ?: return
        val radiusSM = intent.getIntExtra(RADIUS_SM, 50)
        val forceRefresh = intent.getBooleanExtra(FORCE_REFRESH, false)

        val cachedFile = wxCache.getCachedFile(stationId)
        if (forceRefresh) {
            // If force refresh is requested, delete the cached files
            cachedFile.delete()
        }

        Log.d(TAG, "getPirepText: stationId=$stationId, forceRefresh=$forceRefresh")

        // A copy that can't be read is deleted as it's read, so it's fetched again
        var pirep = wxCache.deserializeObject<Pirep>(stationId)
        if (pirep == null) {
            var xmlFile: File? = null
            try {
                xmlFile = wxCache.createTempFile()
                val query = "id=$stationId&distance=$radiusSM&format=xml"
                Log.d(TAG, "getPirepText: query=$query")
                val fetched = try {
                    if (fetchFromNoaa("/api/data/pirep", query, xmlFile)) {
                        PirepParser.parse(xmlFile, location, radiusSM)
                    } else null
                } catch (_: NetworkUtils.NoContentException) {
                    // No PIREPs in the area: the API answers 204 with no body.
                    // That's no error, and keeps for as long as a list would.
                    Pirep()
                }
                fetched?.let {
                    it.stationId = stationId
                    pirep = it
                    wxCache.serializeObject(it, stationId)
                }
            } catch (e: Exception) {
                showToast(this, "Unable to fetch PIREP: " + e.message)
            } finally {
                // Clean up the temporary file
                xmlFile?.delete()
            }
        }
        // Send the Pirep
        val result = Result(
            action = ACTION_GET_PIREP,
            type = TYPE_TEXT,
            result = pirep ?: Pirep()
        )
        Events.post(result)
    }

    companion object {
        private val TAG = PirepService::class.java.simpleName
        private const val CACHE_MAX_AGE = HOUR_IN_MILLIS
        private const val PIREP_RADIUS_SM = 50

        fun startService(context: Context, stationId: String, location: Location, refresh: Boolean) {
            val intent = Intent(context, PirepService::class.java).apply {
                setAction(ACTION_GET_PIREP)
                putExtra(STATION_ID, stationId)
                putExtra(TYPE, TYPE_TEXT)
                putExtra(RADIUS_SM, PIREP_RADIUS_SM)
                putExtra(LOCATION, location)
                putExtra(FORCE_REFRESH, refresh)
            }
            ServiceStarter.start(context, intent)
        }
    }
}
