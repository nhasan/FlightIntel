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
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.PreferencesActivity
import com.nadmm.airports.R
import com.nadmm.airports.data.DownloadActivity
import com.nadmm.airports.ui.FlightIntelTheme

class ChartsDownloadActivity : ActivityBase() {
    private val model: ChartsViewModel by viewModels()
    private var localTime by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_compose_drawer)
        findViewById<ComposeView>(R.id.compose_view).setContent {
            FlightIntelTheme {
                ChartDownloads(
                    model, localTime, openDrawer = ::openNavDrawer,
                    settings = { startActivity(Intent(this, PreferencesActivity::class.java)) },
                    downloads = { startActivity(Intent(this, DownloadActivity::class.java)) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        localTime = prefShowLocalTime
        model.resume(prefHomeAirport)
    }

    override fun onStop() {
        if (!isChangingConfigurations) model.leave()
        super.onStop()
    }

    override val selfNavDrawerItem: Int
        get() = R.id.navdrawer_charts
}
