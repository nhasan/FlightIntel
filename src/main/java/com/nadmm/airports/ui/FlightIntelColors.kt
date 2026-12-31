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

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

private val LightPrimary = Color(0xFF1565C0)
private val DarkPrimary = Color(0xFF64B5F6)

internal val FlightIntelLightColors = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2E4FF),
    onPrimaryContainer = Color(0xFF001C39),
    secondary = Color(0xFF545F70),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7E3F8),
    onSecondaryContainer = Color(0xFF1565C0),
    tertiary = Color(0xFFECECEC),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFFF5D9FF),
    onTertiaryContainer = Color(0xFF261431),
    error = Color(0xFFBA1B1B),
    errorContainer = Color(0xFFFFDAD4),
    onError = Color(0xFFFFFFFF),
    onErrorContainer = Color(0xFF410001),
    background = Color(0xFFFDFCFF),
    onBackground = Color(0xFF1B1B1B),
    surface = Color(0xFFFDFCFF),
    onSurface = Color(0xFF1B1B1B),
    surfaceVariant = Color(0xFFDFE2EB),
    onSurfaceVariant = Color(0xFF43474E),
    outline = Color(0xFF73777F),
    outlineVariant = Color(0xFFC3C6CF),
    inverseOnSurface = Color(0xFFF1F0F4),
    inverseSurface = Color(0xFF2F3033),
    inversePrimary = Color(0xFF9FC9FF),
    surfaceDim = Color(0xFFDAD9DD),
    surfaceBright = Color(0xFFFAF9FD),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F3F7),
    surfaceContainer = Color(0xFFEEEDF1),
    surfaceContainerHigh = Color(0xFFE9E8EC),
    surfaceContainerHighest = Color(0xFFE3E2E6),
    surfaceTint = LightPrimary,
)

internal val FlightIntelDarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color(0xFF082F6A),
    primaryContainer = Color(0xFF004883),
    onPrimaryContainer = Color(0xFFD2E4FF),
    secondary = Color(0xFFBBC7DB),
    onSecondary = Color(0xFF263140),
    secondaryContainer = Color(0xFF3C4858),
    onSecondaryContainer = Color(0xFF64B5F6),
    tertiary = Color(0xFF292929),
    onTertiary = Color(0xFFE3E2E6),
    tertiaryContainer = Color(0xFF533F5E),
    onTertiaryContainer = Color(0xFFF5D9FF),
    error = Color(0xFFFFB4A9),
    errorContainer = Color(0xFF930006),
    onError = Color(0xFF680003),
    onErrorContainer = Color(0xFFFFDAD4),
    background = Color(0xFF1B1B1B),
    onBackground = Color(0xFFE3E2E6),
    surface = Color(0xFF1B1B1B),
    onSurface = Color(0xFFE3E2E6),
    surfaceVariant = Color(0xFF43474E),
    onSurfaceVariant = Color(0xFFC3C6CF),
    outline = Color(0xFF8D9199),
    outlineVariant = Color(0xFF43474E),
    inverseOnSurface = Color(0xFF1B1B1B),
    inverseSurface = Color(0xFFE3E2E6),
    inversePrimary = Color(0xFF0060AB),
    surfaceDim = Color(0xFF131313),
    surfaceBright = Color(0xFF393939),
    surfaceContainerLowest = Color(0xFF0E0E0E),
    surfaceContainerLow = Color(0xFF1B1B1B),
    surfaceContainer = Color(0xFF1F1F1F),
    surfaceContainerHigh = Color(0xFF2A2A2A),
    surfaceContainerHighest = Color(0xFF353535),
    surfaceTint = DarkPrimary,
)
