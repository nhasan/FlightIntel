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

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import com.nadmm.airports.ActivityBase

/** Only temporary visits stay in the current host. The picker is reachable through Settings. */
internal class AppDrawerNavigation<T : NavKey>(
    private val settings: T,
    private val downloads: T,
    private val about: T,
) {
    fun route(destination: DrawerDestination): T? = when (destination) {
        DrawerDestination.SETTINGS -> settings
        DrawerDestination.DOWNLOADS -> downloads
        DrawerDestination.ABOUT -> about
        else -> null
    }
}

/** The active row just dismisses the drawer. Only replacing a screen can discard its work. */
internal fun DrawerDestination.shouldOpenFrom(
    current: DrawerDestination,
    confirmExit: (DrawerDestination) -> Boolean,
): Boolean = this != current && (!replacesScreen || !confirmExit(this))

internal fun ActivityBase.openDestination(destination: DrawerDestination) {
    val activity = destination.activity ?: return
    if (isFinishing || isDestroyed) return
    startActivity(Intent(this, activity))
    finish()
}

@Composable
internal fun <T : NavKey> ActivityBase.AppDrawerContent(
    current: DrawerDestination, navigation: AppDrawerNavigation<T>, active: () -> Boolean, open: (T) -> Unit,
    confirmExit: (DrawerDestination) -> Boolean = { false },
    content: @Composable (openDrawer: () -> Unit) -> Unit,
) {
    // The entry may have left during the drawer's close animation.
    FlightIntelDrawer(current, onSelect = { destination ->
        if (active() && destination.shouldOpenFrom(current, confirmExit)) {
            navigation.route(destination)?.let(open) ?: openDestination(destination)
        }
    }, content = content)
}
