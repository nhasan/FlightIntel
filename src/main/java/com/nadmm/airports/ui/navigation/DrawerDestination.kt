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

package com.nadmm.airports.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.nadmm.airports.AppRoute
import com.nadmm.airports.R

internal enum class DrawerSection(@param:StringRes val title: Int?) {
    FLIGHT(R.string.drawer_flight_info),
    TOOLS(R.string.drawer_pilot_tools),
    APP(null),
}

/** Declaration order is also the visual and accessibility order in the drawer. */
internal enum class DrawerDestination(
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    val route: AppRoute?,
    val section: DrawerSection,
) {
    AIRPORTS(
        R.string.title_navdrawer_afd, R.drawable.ic_outline_airplanemode_active_24,
        AppRoute.AIRPORTS, DrawerSection.FLIGHT,
    ),
    WEATHER(
        R.string.title_navdrawer_wx, R.drawable.ic_outline_cloud_24,
        AppRoute.WEATHER, DrawerSection.FLIGHT,
    ),
    OBSTACLES(
        R.string.title_navdrawer_dof, R.drawable.ic_outline_cell_tower_24,
        AppRoute.OBSTACLES, DrawerSection.FLIGHT,
    ),
    TFRS(
        R.string.title_navdrawer_tfr, R.drawable.ic_outline_report_24,
        AppRoute.TFRS, DrawerSection.FLIGHT,
    ),
    LIBRARY(
        R.string.title_navdrawer_library, R.drawable.ic_outline_local_library_24,
        AppRoute.LIBRARY, DrawerSection.FLIGHT,
    ),
    CHARTS(
        R.string.title_navdrawer_charts, R.drawable.ic_outline_table_chart_24,
        AppRoute.CHARTS, DrawerSection.FLIGHT,
    ),
    SCRATCH_PAD(
        R.string.title_navdrawer_scratchpad, R.drawable.ic_outline_draw_24,
        AppRoute.SCRATCH_PAD, DrawerSection.TOOLS,
    ),
    CLOCKS(
        R.string.title_navdrawer_clocks, R.drawable.ic_outline_access_time_24,
        AppRoute.CLOCKS, DrawerSection.TOOLS,
    ),
    E6B(
        R.string.title_navdrawer_e6b, R.drawable.ic_outline_calculate_24,
        AppRoute.E6B, DrawerSection.TOOLS,
    ),
    CHECKLISTS(
        R.string.title_navdrawer_checklists, R.drawable.ic_outline_checklist_24,
        AppRoute.CHECKLISTS, DrawerSection.TOOLS,
    ),
    SETTINGS(R.string.title_navdrawer_settings, R.drawable.ic_outline_settings_24, null, DrawerSection.APP),
    DOWNLOADS(R.string.downloads, R.drawable.ic_outline_download_24, null, DrawerSection.APP),
    ABOUT(R.string.about, R.drawable.ic_outline_info_24, null, DrawerSection.APP);

    // Settings, Downloads and About are temporary visits, even with an active timer.
    val replacesScreen: Boolean get() = route != null

    companion object {
        val sections = entries.groupBy { it.section }
    }
}
