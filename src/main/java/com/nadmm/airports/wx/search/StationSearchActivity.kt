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

package com.nadmm.airports.wx.search

import android.content.Intent
import android.location.Location
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.data.DatabaseManager.LocationColumns
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.wx.NearbyWxActivity
import com.nadmm.airports.wx.NoaaService
import com.nadmm.airports.wx.WxDetailActivity

class StationSearchActivity : ActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FlightIntelTheme {
                StationSearchScreen(viewModel(), ::finish, ::openStation, ::openNearby)
            }
        }
    }

    private fun openStation(id: String) {
        startActivity(Intent(this, WxDetailActivity::class.java).putExtra(NoaaService.STATION_ID, id))
    }

    private fun openNearby(station: SearchStation) {
        val origin = Location("").apply {
            latitude = station.latitude ?: return
            longitude = station.longitude ?: return
        }
        startActivity(Intent(this, NearbyWxActivity::class.java).apply {
            putExtra(NoaaService.STATION_ID, station.id)
            putExtra(LocationColumns.LOCATION, origin)
            putExtra(LocationColumns.RADIUS, prefNearbyRadius)
        })
    }
}
