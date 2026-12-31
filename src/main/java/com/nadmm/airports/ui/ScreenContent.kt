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

package com.nadmm.airports.ui

import android.content.res.Configuration
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A landscape phone can use a wide layout while keeping phone typography. */
internal class ScreenLayout(smallestWidthDp: Int, orientation: Int, val fontScale: Float) {
    val isTablet = smallestWidthDp >= 600
    val isLandscape = orientation == Configuration.ORIENTATION_LANDSCAPE
    val isWide = isTablet || isLandscape

    /** Check the space inside the current pane, allowing more room when the user enlarges text. */
    fun fitsTwoColumns(width: Dp, minWidth: Dp = 600.dp) =
        isWide && width >= minWidth * fontScale.coerceAtLeast(1f)
}

internal val screenLayout: ScreenLayout
    @Composable get() {
        val config = LocalConfiguration.current
        return ScreenLayout(config.smallestScreenWidthDp, config.orientation, LocalDensity.current.fontScale)
    }

internal val ScreenPadding = 16.dp

internal fun screenContentPadding(top: Dp = 0.dp, bottom: Dp = ScreenPadding) =
    PaddingValues(start = ScreenPadding, top = top, end = ScreenPadding, bottom = bottom)

/** The app bar handles the top inset. Keep content clear of side cutouts, navigation and the keyboard. */
internal val screenInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)

/** Controls above a map avoid side bars and cutouts without reserving space for the navigation bar. */
internal val screenSideInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)

/** A scrolling column with the shared page padding and spacing. */
@Composable
fun ScreenColumn(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(screenInsets)
            .verticalScroll(scrollState)
            .padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(ScreenPadding),
        content = content,
    )
}
