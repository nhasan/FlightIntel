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

import android.content.Intent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.PreferencesActivity
import com.nadmm.airports.R
import com.nadmm.airports.aeronav.DtppActivity
import com.nadmm.airports.aeronav.PublicationViewModel
import com.nadmm.airports.aeronav.PublicationViewer
import com.nadmm.airports.afd.chart.AirportChartsActivity
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.LocationColumns
import com.nadmm.airports.data.DownloadActivity
import com.nadmm.airports.dof.NearbyObstaclesActivity
import com.nadmm.airports.notams.NotamActivity
import com.nadmm.airports.tfr.TfrListActivity
import com.nadmm.airports.ui.FavoriteFeedback
import com.nadmm.airports.ui.Feedback
import com.nadmm.airports.ui.dial
import com.nadmm.airports.ui.openMap
import com.nadmm.airports.ui.rememberFavoriteFeedback
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.TimeUtils
import com.nadmm.airports.wx.NearbyWxActivity
import com.nadmm.airports.wx.NoaaService
import com.nadmm.airports.wx.WxDetailActivity

@Composable
internal fun ActivityBase.AirportDetailsPage(
    model: AirportDetailsViewModel, localTime: Boolean,
    navigate: () -> Unit, search: () -> Unit, open: (AirportRoute) -> Unit,
) {
    val publications: PublicationViewModel = viewModel()
    val result = airportResult(model.details)
    val data = result.data
    val list = rememberLazyListState()
    val hidden by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }

    fun load() {
        val options = AirportDetailsOptions(prefHomeAirport, prefNearbyRadius)
        model.details.load(options) { model.catalog.details(options) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { load() }
    LifecycleStartEffect(publications) {
        onStopOrDispose { if (!isChangingConfigurations) publications.dismiss() }
    }
    AirportPageLayout(
        "Airport Details", navigate, search, if (hidden) data?.overview?.toolbarSubtitle else null,
    ) {
        if (data == null) {
            AirportStatus(
                result.loading, "Airport details unavailable.", if (model.catalog.site.isBlank()) null else ::load,
            )
            return@AirportPageLayout
        }
        // Only a completed return refreshes the feeds. A predictive Back preview can be cancelled.
        key(data) {
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                if (data.homeCode == prefHomeAirport && data.radius == prefNearbyRadius) {
                    publications.resume(data.overview.airport.faa, data.graphics)
                    model.start(data, prefShowLocalTime, savedWeatherOnly())
                }
            }
        }
        val favoriteIds by model.favoriteIds.collectAsStateWithLifecycle(emptySet())
        val tfrs by model.tfrs.collectAsStateWithLifecycle()
        val notams by model.notams.collectAsStateWithLifecycle()
        val weather by model.weather.collectAsStateWithLifecycle()
        val datis by model.datis.collectAsStateWithLifecycle()
        val refreshing by model.refreshing.collectAsStateWithLifecycle()
        val warning = tfrs?.cachedAt?.let {
            getString(R.string.tfr_cached_warning, TimeUtils.formatDateTimeYear(this, it))
        }
        val feedback = rememberFavoriteFeedback(model.airportActions)
        FavoriteFeedback(model.stationActions, feedback)
        PublicationViewer(publications, localTime)
        AirportDetailsScreen(
            data, data.overview.airport.siteNumber in favoriteIds, tfrs, warning, notams, weather, refreshing,
            datis, localTime, remember(data, feedback, open) { actions(model, data, feedback, open) },
            feedback, publications, downloads = { startActivity(Intent(this, DownloadActivity::class.java)) },
            list = list,
        )
    }
}

private fun ActivityBase.savedWeatherOnly() = !NetworkUtils.canDownloadData(this)

private fun ActivityBase.actions(
    model: AirportDetailsViewModel, data: AirportDetailsData, feedback: Feedback, open: (AirportRoute) -> Unit,
): AirportOverviewActions {
    val airport = data.overview.airport
    val site = airport.siteNumber
    return AirportOverviewActions(
        favorite = { model.airportActions.setFavorite(site, it, airport.code) },
        map = feedback::openMap,
        notams = { openAirportNotams(site) },
        keyNotam = { openAirportNotams(site, it) },
        tfrs = { startActivity(TfrListActivity.nearAirport(this, airport.code, data.location)) },
        retry = { model.refresh(savedWeatherOnly(), it) },
        refresh = { model.refresh(savedWeatherOnly()) },
        stationActions = model.stationActions,
        station = { id ->
            startActivity(Intent(this, WxDetailActivity::class.java).apply {
                putExtra(NoaaService.STATION_ID, id)
                putExtra(Airports.SITE_NUMBER, site)
            })
        },
        nearbyWeather = {
            startActivity(Intent(this, NearbyWxActivity::class.java).apply {
                putExtra(LocationColumns.LOCATION, data.location)
                putExtra(LocationColumns.RADIUS, data.radius)
                putExtra(Airports.ICAO_CODE, airport.icao)
                putExtra(Airports.FAA_CODE, airport.faa)
            })
        },
        dial = feedback::dial,
        open = { destination ->
            when (destination) {
                is AirportDestination.Navaid -> open(AirportRoute.Navaid(destination))
                AirportDetailPage.NAVAIDS -> open(AirportRoute.NearbyNavaids)
                AirportDetailPage.FREQUENCIES, AirportDetailPage.CONTACTS ->
                    open(AirportRoute.Communications(destination == AirportDetailPage.CONTACTS))
                AirportDetailPage.PROCEDURES ->
                    startActivity(Intent(this, DtppActivity::class.java).putExtra(Airports.SITE_NUMBER, site))
                AirportDetailPage.CHARTS ->
                    startActivity(Intent(this, AirportChartsActivity::class.java).putExtra(Airports.SITE_NUMBER, site))
                AirportDetailPage.AIRPORTS -> startActivity(NearbyAirportsActivity.nearAirport(this, airport))
                AirportDetailPage.OBSTACLES -> startActivity(NearbyObstaclesActivity.nearAirport(this, airport))
                AirportDetailPage.SETTINGS -> startActivity(Intent(this, PreferencesActivity::class.java))
            }
        },
        toggleDatis = model::toggleDatis,
        runway = { open(AirportRoute.Runway(it)) },
    )
}

internal fun ActivityBase.openAirportNotams(site: String, noticeKey: String? = null) {
    startActivity(NotamActivity.airport(this, site, noticeKey))
}
