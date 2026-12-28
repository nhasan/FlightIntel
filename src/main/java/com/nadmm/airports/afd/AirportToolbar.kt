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

package com.nadmm.airports.afd

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.nadmm.airports.R

/** Each page supplies its title when its view is created, including after Back or rotation. */
internal class AirportToolbarState {
    var title by mutableStateOf(DETAILS)
        private set
    var subtitle by mutableStateOf<String?>(null)
        private set

    fun showDetails(airport: String? = null) {
        title = DETAILS
        subtitle = airport
    }

    fun showPage(title: String) {
        this.title = title
        subtitle = null
    }

    private companion object {
        const val DETAILS = "Airport Details"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AirportToolbar(
    title: String,
    subtitle: String?,
    navigate: () -> Unit,
    search: () -> Unit,
    home: Boolean = false,
    behavior: TopAppBarScrollBehavior? = null,
    actions: @Composable () -> Unit = {},
) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        subtitle = {
            if (!subtitle.isNullOrBlank()) Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        navigationIcon = {
            IconButton(onClick = navigate) {
                if (home) Icon(painterResource(R.drawable.ic_outline_menu_24), stringResource(R.string.drawer_open))
                else Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Back")
            }
        },
        actions = {
            IconButton(onClick = search) {
                Icon(painterResource(R.drawable.ic_outline_search_24), stringResource(R.string.search_hint))
            }
            actions()
        },
        scrollBehavior = behavior,
    )
}
