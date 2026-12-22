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

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.TabPagerActivityBase
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.UiUtils.showToast

/** A weather station's reports and charts as tabs, under the station's header. */
class WxDetailActivity : TabPagerActivityBase() {
    private val model: StationDetailViewModel by viewModels()
    private val tabNameFragmentMap = mapOf(
        "METAR" to MetarFragment::class.java,
        "TAF" to TafFragment::class.java,
        "PIREP" to PirepFragment::class.java,
        "WINDS ALOFT" to WindsAloftFragment::class.java,
        "GFA" to GfaFragment::class.java,
        "AREA FORECAST" to AreaForecastFragment::class.java,
        "AIRMET/SIGMET" to AirSigmetGraphicFragment::class.java,
        "PROG CHARTS" to ProgChartFragment::class.java,
        "ICING" to IcingFragment::class.java
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setActionBarTitle("Weather", null)

        val args = intent.extras
        tabNameFragmentMap.forEach { name, fragment ->
            addTab(name, fragment, args)
        }

        if (model.id.isBlank()) {
            finish()
            return
        }
        setPagerHeader(ComposeView(this).apply {
            setContent {
                FlightIntelTheme {
                    val state by model.state.collectAsStateWithLifecycle()
                    val favorite by model.favorite.collectAsStateWithLifecycle(initialValue = null)
                    LaunchedEffect(model) {
                        model.messages.collect { showToast(context, it) }
                    }
                    WxStationHeader(model.id, state, favorite, model::setFavorite, ::dial)
                }
            }
        })
    }

    private fun dial(number: String) {
        try {
            startActivity(Intent(Intent.ACTION_DIAL, "tel:${DataUtils.decodePhoneNumber(number)}".toUri()))
        } catch (_: ActivityNotFoundException) {
            showToast(this, "No phone app available.")
        }
    }
}
