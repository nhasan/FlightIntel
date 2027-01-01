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

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified

private val phoneTypography = Typography()
// Scale all styles from Material 3's 14 sp bodyMedium to 17 sp. Compose applies the user's font scale.
private val tabletTypography = phoneTypography.scaled(17f / 14f)

internal val ScreenLayout.typography: Typography
    get() = if (isTablet) tabletTypography else phoneTypography

/** Share the window's light and dark palettes and scale Material typography for tablets. */
@Composable
fun FlightIntelTheme(content: @Composable () -> Unit) {
    val colorScheme = if (isSystemInDarkTheme()) FlightIntelDarkColors else FlightIntelLightColors
    MaterialTheme(colorScheme = colorScheme, typography = screenLayout.typography) {
        // Content placed directly on the window has no Surface to supply a text color.
        CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground, content = content)
    }
}

private fun Typography.scaled(factor: Float): Typography {
    fun TextUnit.scaled() = if (isSpecified) this * factor else this
    fun TextStyle.scaled() = copy(
        fontSize = fontSize.scaled(),
        lineHeight = lineHeight.scaled(),
        letterSpacing = letterSpacing.scaled(),
    )
    return copy(
        displayLarge = displayLarge.scaled(),
        displayMedium = displayMedium.scaled(),
        displaySmall = displaySmall.scaled(),
        headlineLarge = headlineLarge.scaled(),
        headlineMedium = headlineMedium.scaled(),
        headlineSmall = headlineSmall.scaled(),
        titleLarge = titleLarge.scaled(),
        titleMedium = titleMedium.scaled(),
        titleSmall = titleSmall.scaled(),
        bodyLarge = bodyLarge.scaled(),
        bodyMedium = bodyMedium.scaled(),
        bodySmall = bodySmall.scaled(),
        labelLarge = labelLarge.scaled(),
        labelMedium = labelMedium.scaled(),
        labelSmall = labelSmall.scaled(),
    )
}
