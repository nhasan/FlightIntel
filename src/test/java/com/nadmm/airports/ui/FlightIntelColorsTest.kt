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

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.reflect.KProperty1
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

class FlightIntelColorsTest {
    @Test fun bothSchemesKeepTheOriginalMaterialColors() {
        fun expect(role: KProperty1<ColorScheme, Color>, light: Long, dark: Long) {
            assertEquals("Light ${role.name}", Color(light), role.get(FlightIntelLightColors))
            assertEquals("Dark ${role.name}", Color(dark), role.get(FlightIntelDarkColors))
        }

        expect(ColorScheme::primary, 0xFF1565C0, 0xFF64B5F6)
        expect(ColorScheme::onPrimary, 0xFFFFFFFF, 0xFF082F6A)
        expect(ColorScheme::primaryContainer, 0xFFD2E4FF, 0xFF004883)
        expect(ColorScheme::onPrimaryContainer, 0xFF001C39, 0xFFD2E4FF)
        expect(ColorScheme::secondary, 0xFF545F70, 0xFFBBC7DB)
        expect(ColorScheme::onSecondary, 0xFFFFFFFF, 0xFF263140)
        expect(ColorScheme::secondaryContainer, 0xFFD7E3F8, 0xFF3C4858)
        expect(ColorScheme::onSecondaryContainer, 0xFF1565C0, 0xFF64B5F6)
        expect(ColorScheme::tertiary, 0xFFECECEC, 0xFF292929)
        expect(ColorScheme::onTertiary, 0xFF000000, 0xFFE3E2E6)
        expect(ColorScheme::tertiaryContainer, 0xFFF5D9FF, 0xFF533F5E)
        expect(ColorScheme::onTertiaryContainer, 0xFF261431, 0xFFF5D9FF)
        expect(ColorScheme::error, 0xFFBA1B1B, 0xFFFFB4A9)
        expect(ColorScheme::errorContainer, 0xFFFFDAD4, 0xFF930006)
        expect(ColorScheme::onError, 0xFFFFFFFF, 0xFF680003)
        expect(ColorScheme::onErrorContainer, 0xFF410001, 0xFFFFDAD4)
        expect(ColorScheme::background, 0xFFFDFCFF, 0xFF1B1B1B)
        expect(ColorScheme::onBackground, 0xFF1B1B1B, 0xFFE3E2E6)
        expect(ColorScheme::surface, 0xFFFDFCFF, 0xFF1B1B1B)
        expect(ColorScheme::onSurface, 0xFF1B1B1B, 0xFFE3E2E6)
        expect(ColorScheme::surfaceVariant, 0xFFDFE2EB, 0xFF43474E)
        expect(ColorScheme::onSurfaceVariant, 0xFF43474E, 0xFFC3C6CF)
        expect(ColorScheme::outline, 0xFF73777F, 0xFF8D9199)
        expect(ColorScheme::outlineVariant, 0xFFC3C6CF, 0xFF43474E)
        expect(ColorScheme::inverseOnSurface, 0xFFF1F0F4, 0xFF1B1B1B)
        expect(ColorScheme::inverseSurface, 0xFF2F3033, 0xFFE3E2E6)
        expect(ColorScheme::inversePrimary, 0xFF9FC9FF, 0xFF0060AB)
        expect(ColorScheme::surfaceDim, 0xFFDAD9DD, 0xFF131313)
        expect(ColorScheme::surfaceBright, 0xFFFAF9FD, 0xFF393939)
        expect(ColorScheme::surfaceContainerLowest, 0xFFFFFFFF, 0xFF0E0E0E)
        expect(ColorScheme::surfaceContainerLow, 0xFFF4F3F7, 0xFF1B1B1B)
        expect(ColorScheme::surfaceContainer, 0xFFEEEDF1, 0xFF1F1F1F)
        expect(ColorScheme::surfaceContainerHigh, 0xFFE9E8EC, 0xFF2A2A2A)
        expect(ColorScheme::surfaceContainerHighest, 0xFFE3E2E6, 0xFF353535)
        expect(ColorScheme::surfaceTint, 0xFF1565C0, 0xFF64B5F6)
    }

    @Test fun androidWindowAndAccentMatchTheComposeSchemes() {
        fun checkWindow(directory: String, scheme: ColorScheme) {
            val resources = themes(directory)
            val theme = resources.named("style", "Theme.FlightIntel")
            assertEquals("@color/window_background", theme.named("item", "android:colorBackground").textContent)
            assertEquals("@color/window_accent", theme.named("item", "android:colorAccent").textContent)
            assertEquals("$directory background", scheme.background, resources.color("window_background"))
            assertEquals("$directory accent", scheme.primary, resources.color("window_accent"))
        }

        checkWindow("values", FlightIntelLightColors)
        checkWindow("values-night", FlightIntelDarkColors)
    }

    @Test fun splashUsesTheWindowBackgroundAndHandsOffToTheAppTheme() {
        val launcher = themes("values").named("style", "Theme.FlightIntel.Launcher")
        assertEquals("@color/window_background", launcher.named("item", "windowSplashScreenBackground").textContent)
        assertEquals("@style/Theme.FlightIntel", launcher.named("item", "postSplashScreenTheme").textContent)
    }

    private fun themes(directory: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(File("src/main/res/$directory/themes.xml")).documentElement

    private fun Element.named(tag: String, name: String): Element {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }.single { it.getAttribute("name") == name }
    }

    private fun Element.color(name: String): Color {
        val rgb = named("color", name).textContent.trim().removePrefix("#")
        return Color("FF$rgb".toLong(16))
    }
}
