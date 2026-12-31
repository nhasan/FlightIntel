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

import android.util.TypedValue
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import com.nadmm.airports.R

/** Share the window's light and dark palettes and scale Material typography for tablets. */
@Composable
fun FlightIntelTheme(content: @Composable () -> Unit) {
    val colorScheme = if (isSystemInDarkTheme()) FlightIntelDarkColors else FlightIntelLightColors
    val resources = LocalResources.current
    val typography = remember(resources) {
        // small_text_size is 14sp, Material's bodyMedium, except where a
        // larger screen asks for more
        val size = TypedValue().also { resources.getValue(R.dimen.small_text_size, it, true) }
        Typography().scaled(TypedValue.complexToFloat(size.data) / 14f)
    }
    MaterialTheme(colorScheme = colorScheme, typography = typography) {
        // Content placed directly on the window has no Surface to supply a text color.
        CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground, content = content)
    }
}

private fun Typography.scaled(factor: Float): Typography {
    if (factor == 1f) return this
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
