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

package com.nadmm.airports.wx

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** Station plots and their legend use the same aviation colors in both themes. */
internal val FlightCategory.baseColor: Color
    get() = when (this) {
        FlightCategory.VFR -> Color(0xFF00A020)
        FlightCategory.MVFR -> Color(0xFF0090E0)
        FlightCategory.IFR -> Color(0xFFC02000)
        FlightCategory.LIFR -> Color(0xFFC800A0)
        FlightCategory.UNKNOWN -> Color(0xFF888888)
    }

/** Adjust text and symbols for the surrounding surface. Keep dark IFR red distinct from LIFR magenta. */
internal fun FlightCategory.contentColor(dark: Boolean): Color = when {
    !dark -> lerp(baseColor, Color.Black, 0.23f)
    this == FlightCategory.IFR -> Color(0xFFFF6666)
    else -> lerp(baseColor, Color.White, 0.34f)
}

@Composable
internal fun FlightCategory.contentColor(): Color = contentColor(isSystemInDarkTheme())
