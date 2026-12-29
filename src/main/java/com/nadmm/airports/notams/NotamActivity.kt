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

package com.nadmm.airports.notams

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.sqlite.SQLiteException
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.afd.withAirport
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Companion.DB_FADDS
import com.nadmm.airports.data.DatabaseManager.Nav1
import com.nadmm.airports.ui.FlightIntelTheme
import java.time.DateTimeException
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One facility, one visit, including maps opened from the list. */
class NotamActivity : ActivityBase() {
    private val model: NotamViewModel by viewModels()
    private var localTime by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (model.state.value.target == null) open()
        val initialKey = intent.getStringExtra(EXTRA_NOTICE)
        setContent {
            FlightIntelTheme {
                NotamHost(model, localTime, initialKey, onRefresh = {
                    if (model.state.value.target == null) open() else model.refresh()
                })
            }
        }
    }

    private fun open() {
        lifecycleScope.launch {
            val target = withContext(Dispatchers.IO) {
                try {
                    resolveTarget()
                } catch (_: SQLiteException) {
                    null
                }
            }
            model.start(target)
        }
    }

    private fun resolveTarget(): NotamTarget? {
        val site = intent.getStringExtra(Airports.SITE_NUMBER)
        if (site == null) {
            val id = intent.getStringExtra(Nav1.NAVAID_ID)?.takeIf(String::isNotBlank) ?: return null
            val type = intent.getStringExtra(Nav1.NAVAID_TYPE)?.takeIf(String::isNotBlank) ?: return null
            return NotamTarget(id, intent.getStringExtra(Nav1.NAVAID_NAME), type)
        }
        return getDatabase(DB_FADDS).withAirport(site) { c ->
            val id = c.getString(c.getColumnIndexOrThrow(Airports.FAA_CODE))?.takeIf(String::isNotBlank)
                ?: return@withAirport null
            val zone = c.getString(c.getColumnIndexOrThrow(Airports.TIMEZONE_ID))?.takeIf(String::isNotBlank)?.let {
                try { ZoneId.of(it) } catch (_: DateTimeException) { null }
            }
            NotamTarget(
                id, c.getString(c.getColumnIndexOrThrow(Airports.FACILITY_NAME)),
                zone = zone, airport = position(c),
            )
        }
    }

    private fun position(c: Cursor): NotamPosition? {
        val lat = c.getColumnIndex(Airports.REF_LATTITUDE_DEGREES)
        val lon = c.getColumnIndex(Airports.REF_LONGITUDE_DEGREES)
        if (lat < 0 || lon < 0 || c.isNull(lat) || c.isNull(lon)) return null
        return NotamPosition(c.getDouble(lat), c.getDouble(lon))
    }

    override fun onResume() {
        super.onResume()
        localTime = prefShowLocalTime
    }

    companion object {
        private const val EXTRA_NOTICE = "noticeKey"

        internal fun airport(context: Context, site: String, noticeKey: String? = null) =
            Intent(context, NotamActivity::class.java)
                .putExtra(Airports.SITE_NUMBER, site)
                .putExtra(EXTRA_NOTICE, noticeKey)

        internal fun navaid(context: Context, id: String, type: String, name: String?) =
            Intent(context, NotamActivity::class.java)
                .putExtra(Nav1.NAVAID_ID, id)
                .putExtra(Nav1.NAVAID_TYPE, type)
                .putExtra(Nav1.NAVAID_NAME, name)
    }
}
