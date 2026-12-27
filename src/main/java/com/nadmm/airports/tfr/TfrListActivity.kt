/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2022 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.ui.FlightIntelTheme

class TfrListActivity : ActivityBase() {
    private val model: TfrListViewModel by viewModels()
    private var localTime by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val nearby = intent.hasExtra(LOCATION)
        val content: @Composable () -> Unit = {
            FlightIntelTheme {
                val state by model.state.collectAsStateWithLifecycle()
                TfrListScreen(
                    this, model, state, localTime,
                    navigate = if (nearby) ::finish else ::openNavDrawer,
                    open = { open(it, state) },
                )
            }
        }
        if (nearby) {
            setContent(content = content)
        } else {
            setContentView(R.layout.activity_compose_drawer)
            findViewById<ComposeView>(R.id.compose_view).setContent(content)
        }
    }

    override fun onResume() {
        super.onResume()
        localTime = prefShowLocalTime
    }

    private fun open(tfr: Tfr, state: TfrListState) {
        val intent = Intent(this, TfrDetailActivity::class.java).putExtra(EXTRA_TFR, tfr)
        if (state.preview != null) intent.putExtra(EXTRA_PREVIEW_AT, state.now)
        state.cachedAt?.let { intent.putExtra(EXTRA_CACHED_AT, it) }
        startActivity(intent)
    }

    override val selfNavDrawerItem: Int
        get() = if (intent.hasExtra(LOCATION)) NAVDRAWER_ITEM_INVALID else R.id.navdrawer_tfr

    companion object {
        const val EXTRA_TFR = "TFR"
        internal const val EXTRA_CACHED_AT = "cachedAt"
        internal const val EXTRA_PREVIEW_AT = "previewAt"
        internal const val AIRPORT = "airport"
        internal const val LOCATION = "location"

        fun nearAirport(context: Context, airport: String, location: Location) =
            Intent(context, TfrListActivity::class.java)
                .putExtra(AIRPORT, airport)
                .putExtra(LOCATION, Location(location).apply {
                    // Airport Details passes field elevation in feet. GeoUtils expects meters.
                    if (hasAltitude()) altitude *= 0.3048
                })
    }
}
