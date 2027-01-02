/*
 * FlightIntel for Pilots
 *
 * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Reserve at least half of a small tablet for the map and cap the line length on large displays. */
internal fun ScreenLayout.noticeTextWidth(width: Dp): Dp {
    if (!isTablet || !fitsTwoColumns(width, minWidth = 720.dp)) return 0.dp
    val scale = fontScale.coerceAtLeast(1f)
    return (width * 0.45f).coerceIn(360.dp * scale, 560.dp * scale)
}

@Composable
internal fun BoxWithConstraintsScope.noticeTextWidth(): Dp {
    val sides = screenSideInsets.asPaddingValues()
    val direction = LocalLayoutDirection.current
    val width = maxWidth - sides.calculateLeftPadding(direction) - sides.calculateRightPadding(direction)
    return screenLayout.noticeTextWidth(width)
}

/** Leave the outer map edge and system bars to MapControls. The inner edge is already safe. */
@Composable
internal fun NoticeMapPanes(textWidth: Dp, text: @Composable () -> Unit, map: @Composable () -> Unit) {
    val split = textWidth > 0.dp
    Row(Modifier.fillMaxSize()) {
        if (split) {
            Box(
                Modifier.windowInsetsPadding(screenInsets.only(WindowInsetsSides.Start + WindowInsetsSides.Bottom))
                    .width(textWidth),
            ) { text() }
            VerticalDivider()
        }
        val insets = if (split) Modifier.consumeWindowInsets(screenSideInsets.only(WindowInsetsSides.Start)) else Modifier
        Box(Modifier.weight(1f).then(insets)) { map() }
    }
}
