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

import android.content.Context
import android.util.TypedValue
import androidx.annotation.AttrRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.google.android.material.color.MaterialColors
import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR

/**
 * The app's Material 3 theme for Compose screens. Its colors are read from
 * the activity's theme, Theme.FlightIntel, so Compose screens and the rest
 * of the app share one palette, in light and dark.
 */
@Composable
fun FlightIntelTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    // The configuration changes with the night mode, which changes the theme
    val configuration = LocalConfiguration.current
    val colorScheme = remember(context, configuration) { colorSchemeFromTheme(context) }
    MaterialTheme(colorScheme = colorScheme, content = content)
}

private fun colorSchemeFromTheme(context: Context): ColorScheme {
    val isLight = TypedValue().let {
        context.theme.resolveAttribute(AppCompatR.attr.isLightTheme, it, true) && it.data != 0
    }
    val base = if (isLight) lightColorScheme() else darkColorScheme()
    fun color(@AttrRes attr: Int, fallback: Color) =
        Color(MaterialColors.getColor(context, attr, fallback.toArgb()))
    return base.copy(
        primary = color(AppCompatR.attr.colorPrimary, base.primary),
        onPrimary = color(MaterialR.attr.colorOnPrimary, base.onPrimary),
        primaryContainer = color(MaterialR.attr.colorPrimaryContainer, base.primaryContainer),
        onPrimaryContainer = color(MaterialR.attr.colorOnPrimaryContainer, base.onPrimaryContainer),
        inversePrimary = color(MaterialR.attr.colorPrimaryInverse, base.inversePrimary),
        secondary = color(MaterialR.attr.colorSecondary, base.secondary),
        onSecondary = color(MaterialR.attr.colorOnSecondary, base.onSecondary),
        secondaryContainer = color(MaterialR.attr.colorSecondaryContainer, base.secondaryContainer),
        onSecondaryContainer = color(MaterialR.attr.colorOnSecondaryContainer, base.onSecondaryContainer),
        tertiary = color(MaterialR.attr.colorTertiary, base.tertiary),
        onTertiary = color(MaterialR.attr.colorOnTertiary, base.onTertiary),
        tertiaryContainer = color(MaterialR.attr.colorTertiaryContainer, base.tertiaryContainer),
        onTertiaryContainer = color(MaterialR.attr.colorOnTertiaryContainer, base.onTertiaryContainer),
        background = color(android.R.attr.colorBackground, base.background),
        onBackground = color(MaterialR.attr.colorOnBackground, base.onBackground),
        surface = color(MaterialR.attr.colorSurface, base.surface),
        onSurface = color(MaterialR.attr.colorOnSurface, base.onSurface),
        surfaceVariant = color(MaterialR.attr.colorSurfaceVariant, base.surfaceVariant),
        onSurfaceVariant = color(MaterialR.attr.colorOnSurfaceVariant, base.onSurfaceVariant),
        surfaceTint = color(AppCompatR.attr.colorPrimary, base.surfaceTint),
        inverseSurface = color(MaterialR.attr.colorSurfaceInverse, base.inverseSurface),
        inverseOnSurface = color(MaterialR.attr.colorOnSurfaceInverse, base.inverseOnSurface),
        error = color(AppCompatR.attr.colorError, base.error),
        onError = color(MaterialR.attr.colorOnError, base.onError),
        errorContainer = color(MaterialR.attr.colorErrorContainer, base.errorContainer),
        onErrorContainer = color(MaterialR.attr.colorOnErrorContainer, base.onErrorContainer),
        outline = color(MaterialR.attr.colorOutline, base.outline),
        outlineVariant = color(MaterialR.attr.colorOutlineVariant, base.outlineVariant),
        surfaceBright = color(MaterialR.attr.colorSurfaceBright, base.surfaceBright),
        surfaceDim = color(MaterialR.attr.colorSurfaceDim, base.surfaceDim),
        surfaceContainerLowest = color(MaterialR.attr.colorSurfaceContainerLowest, base.surfaceContainerLowest),
        surfaceContainerLow = color(MaterialR.attr.colorSurfaceContainerLow, base.surfaceContainerLow),
        surfaceContainer = color(MaterialR.attr.colorSurfaceContainer, base.surfaceContainer),
        surfaceContainerHigh = color(MaterialR.attr.colorSurfaceContainerHigh, base.surfaceContainerHigh),
        surfaceContainerHighest = color(MaterialR.attr.colorSurfaceContainerHighest, base.surfaceContainerHighest),
    )
}

