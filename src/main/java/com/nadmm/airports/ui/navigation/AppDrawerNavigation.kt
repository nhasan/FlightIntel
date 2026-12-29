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

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import com.nadmm.airports.ActivityBase

/** Only temporary visits stay in the current host. The picker is reachable through Settings. */
internal class AppDrawerNavigation<T : NavKey>(private val settings: T, private val downloads: T, private val about: T) {
    fun route(destination: DrawerDestination): T? = when (destination) {
        DrawerDestination.SETTINGS -> settings
        DrawerDestination.DOWNLOADS -> downloads
        DrawerDestination.ABOUT -> about
        else -> null
    }
}

@Composable
internal fun <T : NavKey> ActivityBase.AppDrawerContent(
    current: DrawerDestination, navigation: AppDrawerNavigation<T>, active: () -> Boolean, open: (T) -> Unit,
    content: @Composable (openDrawer: () -> Unit) -> Unit,
) {
    // DrawerContent delivers one selection after the close animation. Its entry may have left by then.
    DrawerContent(current, navigate = { destination ->
        if (active()) navigation.route(destination)?.let(open) ?: openDestination(destination)
    }, content = content)
}
