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
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import com.nadmm.airports.R

/**
 * The app's Material 3 theme for Compose screens, in light and dark.
 *
 * Its colors are the md_theme_* color resources that Theme.FlightIntel
 * also uses, so Compose screens and the screens still built from views
 * share one palette.
 *
 * Its type is Material's, grown on tablets as much as the views' text
 * sizes grow there. The views' text styles map to these roles:
 *
 * | View style   | Compose role                          |
 * |--------------|---------------------------------------|
 * | TextSmaller  | bodySmall                             |
 * | TextSmall    | bodyMedium                            |
 * | TextMedium   | bodyLarge                             |
 * | TextTitle    | titleMedium                           |
 * | .Light       | color onSurfaceVariant                |
 */
@Composable
fun FlightIntelTheme(content: @Composable () -> Unit) {
    val colorScheme = if (isSystemInDarkTheme()) darkColors() else lightColors()
    val resources = LocalResources.current
    val typography = remember(resources) {
        // small_text_size is 14sp, Material's bodyMedium, except where a
        // larger screen asks for more
        val size = TypedValue().also { resources.getValue(R.dimen.small_text_size, it, true) }
        Typography().scaled(TypedValue.complexToFloat(size.data) / 14f)
    }
    MaterialTheme(colorScheme = colorScheme, typography = typography) {
        // Content placed straight on the window, as in a fragment, has no
        // Surface to color its text, which would then be black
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

@Composable
private fun lightColors() = lightColorScheme(
    primary = colorResource(R.color.md_theme_light_primary),
    onPrimary = colorResource(R.color.md_theme_light_onPrimary),
    primaryContainer = colorResource(R.color.md_theme_light_primaryContainer),
    onPrimaryContainer = colorResource(R.color.md_theme_light_onPrimaryContainer),
    secondary = colorResource(R.color.md_theme_light_secondary),
    onSecondary = colorResource(R.color.md_theme_light_onSecondary),
    secondaryContainer = colorResource(R.color.md_theme_light_secondaryContainer),
    onSecondaryContainer = colorResource(R.color.md_theme_light_onSecondaryContainer),
    tertiary = colorResource(R.color.md_theme_light_tertiary),
    onTertiary = colorResource(R.color.md_theme_light_onTertiary),
    tertiaryContainer = colorResource(R.color.md_theme_light_tertiaryContainer),
    onTertiaryContainer = colorResource(R.color.md_theme_light_onTertiaryContainer),
    error = colorResource(R.color.md_theme_light_error),
    errorContainer = colorResource(R.color.md_theme_light_errorContainer),
    onError = colorResource(R.color.md_theme_light_onError),
    onErrorContainer = colorResource(R.color.md_theme_light_onErrorContainer),
    background = colorResource(R.color.md_theme_light_background),
    onBackground = colorResource(R.color.md_theme_light_onBackground),
    surface = colorResource(R.color.md_theme_light_surface),
    onSurface = colorResource(R.color.md_theme_light_onSurface),
    surfaceVariant = colorResource(R.color.md_theme_light_surfaceVariant),
    onSurfaceVariant = colorResource(R.color.md_theme_light_onSurfaceVariant),
    outline = colorResource(R.color.md_theme_light_outline),
    outlineVariant = colorResource(R.color.md_theme_light_outlineVariant),
    inverseOnSurface = colorResource(R.color.md_theme_light_inverseOnSurface),
    inverseSurface = colorResource(R.color.md_theme_light_inverseSurface),
    inversePrimary = colorResource(R.color.md_theme_light_primaryInverse),
    surfaceDim = colorResource(R.color.md_theme_light_surfaceDim),
    surfaceBright = colorResource(R.color.md_theme_light_surfaceBright),
    surfaceContainerLowest = colorResource(R.color.md_theme_light_surfaceContainerLowest),
    surfaceContainerLow = colorResource(R.color.md_theme_light_surfaceContainerLow),
    surfaceContainer = colorResource(R.color.md_theme_light_surfaceContainer),
    surfaceContainerHigh = colorResource(R.color.md_theme_light_surfaceContainerHigh),
    surfaceContainerHighest = colorResource(R.color.md_theme_light_surfaceContainerHighest),
    surfaceTint = colorResource(R.color.md_theme_light_primary),
)

@Composable
private fun darkColors() = darkColorScheme(
    primary = colorResource(R.color.md_theme_dark_primary),
    onPrimary = colorResource(R.color.md_theme_dark_onPrimary),
    primaryContainer = colorResource(R.color.md_theme_dark_primaryContainer),
    onPrimaryContainer = colorResource(R.color.md_theme_dark_onPrimaryContainer),
    secondary = colorResource(R.color.md_theme_dark_secondary),
    onSecondary = colorResource(R.color.md_theme_dark_onSecondary),
    secondaryContainer = colorResource(R.color.md_theme_dark_secondaryContainer),
    onSecondaryContainer = colorResource(R.color.md_theme_dark_onSecondaryContainer),
    tertiary = colorResource(R.color.md_theme_dark_tertiary),
    onTertiary = colorResource(R.color.md_theme_dark_onTertiary),
    tertiaryContainer = colorResource(R.color.md_theme_dark_tertiaryContainer),
    onTertiaryContainer = colorResource(R.color.md_theme_dark_onTertiaryContainer),
    error = colorResource(R.color.md_theme_dark_error),
    errorContainer = colorResource(R.color.md_theme_dark_errorContainer),
    onError = colorResource(R.color.md_theme_dark_onError),
    onErrorContainer = colorResource(R.color.md_theme_dark_onErrorContainer),
    background = colorResource(R.color.md_theme_dark_background),
    onBackground = colorResource(R.color.md_theme_dark_onBackground),
    surface = colorResource(R.color.md_theme_dark_surface),
    onSurface = colorResource(R.color.md_theme_dark_onSurface),
    surfaceVariant = colorResource(R.color.md_theme_dark_surfaceVariant),
    onSurfaceVariant = colorResource(R.color.md_theme_dark_onSurfaceVariant),
    outline = colorResource(R.color.md_theme_dark_outline),
    outlineVariant = colorResource(R.color.md_theme_dark_outlineVariant),
    inverseOnSurface = colorResource(R.color.md_theme_dark_inverseOnSurface),
    inverseSurface = colorResource(R.color.md_theme_dark_inverseSurface),
    inversePrimary = colorResource(R.color.md_theme_dark_primaryInverse),
    surfaceDim = colorResource(R.color.md_theme_dark_surfaceDim),
    surfaceBright = colorResource(R.color.md_theme_dark_surfaceBright),
    surfaceContainerLowest = colorResource(R.color.md_theme_dark_surfaceContainerLowest),
    surfaceContainerLow = colorResource(R.color.md_theme_dark_surfaceContainerLow),
    surfaceContainer = colorResource(R.color.md_theme_dark_surfaceContainer),
    surfaceContainerHigh = colorResource(R.color.md_theme_dark_surfaceContainerHigh),
    surfaceContainerHighest = colorResource(R.color.md_theme_dark_surfaceContainerHighest),
    surfaceTint = colorResource(R.color.md_theme_dark_primary),
)
