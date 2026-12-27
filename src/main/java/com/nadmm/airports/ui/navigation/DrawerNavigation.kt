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
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.ui.composeView

/** The active row just dismisses the drawer. Only replacing a screen can discard its work. */
internal fun DrawerDestination.shouldOpenFrom(
    current: DrawerDestination,
    confirmExit: (DrawerDestination) -> Boolean,
): Boolean = this != current && (!replacesScreen || !confirmExit(this))

internal fun ActivityBase.openDestination(destination: DrawerDestination) {
    if (isFinishing || isDestroyed) return
    startActivity(Intent(this, destination.activity))
    if (destination.replacesScreen) finish()
}

internal fun ActivityBase.setDrawerContent(
    current: DrawerDestination,
    confirmExit: (DrawerDestination) -> Boolean = { false },
    content: @Composable (openDrawer: () -> Unit) -> Unit,
) = setContent {
    FlightIntelTheme { DrawerContent(current, confirmExit, content) }
}

/** A fixed origin makes the same facility list a child screen with its own Back action. */
internal fun FragmentBase.drawerView(
    current: DrawerDestination,
    enabled: Boolean,
    back: () -> Unit = activityBase::finish,
    content: @Composable (navigate: () -> Unit) -> Unit,
) = composeView {
    if (enabled) activityBase.DrawerContent(current, content = content) else content(back)
}

@Composable
private fun ActivityBase.DrawerContent(
    current: DrawerDestination,
    confirmExit: (DrawerDestination) -> Boolean = { false },
    content: @Composable (openDrawer: () -> Unit) -> Unit,
) {
    FlightIntelDrawer(current, onSelect = { destination ->
        if (destination.shouldOpenFrom(current, confirmExit)) openDestination(destination)
    }, content = content)
}
