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

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import android.content.res.Configuration.ORIENTATION_PORTRAIT
import androidx.compose.material3.Typography
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenLayoutTest {
    @Test fun rotatingAPhoneEnablesWideLayoutsButKeepsPhoneType() {
        val portrait = ScreenLayout(599, ORIENTATION_PORTRAIT, 1f)
        val landscape = ScreenLayout(599, ORIENTATION_LANDSCAPE, 1f)
        assertFalse(portrait.isWide)
        assertFalse(portrait.isLandscape)
        assertTrue(landscape.isWide)
        assertTrue(landscape.isLandscape)
        for (layout in listOf(portrait, landscape)) {
            assertFalse(layout.isTablet)
            assertEquals(14.sp, layout.typography.bodyMedium.fontSize)
            assertEquals(Typography(), layout.typography)
        }
    }

    @Test fun tabletsUseWideLayoutsAndLargerTypeStartingAt600Dp() {
        for (width in listOf(600, 840)) {
            for (orientation in listOf(ORIENTATION_PORTRAIT, ORIENTATION_LANDSCAPE)) {
                val layout = ScreenLayout(width, orientation, 1f)
                assertTrue(layout.isWide)
                assertTrue(layout.isTablet)
                assertEquals(17.sp, layout.typography.bodyMedium.fontSize)
            }
        }
    }

    @Test fun sectionIndexUsesTabletPaneWidthAndReservesRoomForEnlargedText() {
        assertEquals(0.dp, ScreenLayout(411, ORIENTATION_LANDSCAPE, 1f).sectionIndexWidth(900.dp))
        val portrait = ScreenLayout(720, ORIENTATION_PORTRAIT, 1f)
        assertEquals(0.dp, portrait.sectionIndexWidth(719.dp))
        assertEquals(320.dp, portrait.sectionIndexWidth(720.dp))
        assertEquals(360.dp, portrait.sectionIndexWidth(720.dp, minWidth = 360.dp))
        val largeText = ScreenLayout(800, ORIENTATION_LANDSCAPE, 1.5f)
        assertEquals(0.dp, largeText.sectionIndexWidth(1079.dp))
        assertEquals(480.dp, largeText.sectionIndexWidth(1080.dp))
        assertEquals(540.dp, largeText.sectionIndexWidth(1080.dp, minWidth = 360.dp))
        assertEquals(570.dp, largeText.sectionIndexWidth(2100.dp))
    }

    @Test fun noticeMapReservesRoomForBothPanesAndCapsReadingWidth() {
        assertEquals(0.dp, ScreenLayout(599, ORIENTATION_LANDSCAPE, 1f).noticeTextWidth(1200.dp))
        val tablet = ScreenLayout(720, ORIENTATION_PORTRAIT, 1f)
        assertEquals(0.dp, tablet.noticeTextWidth(719.dp))
        assertEquals(360.dp, tablet.noticeTextWidth(720.dp))
        assertEquals(450.dp, tablet.noticeTextWidth(1000.dp))
        assertEquals(560.dp, tablet.noticeTextWidth(1600.dp))
    }

    @Test fun enlargedNoticeTextRequiresMoreUsableWidthAfterInsets() {
        val tablet = ScreenLayout(800, ORIENTATION_LANDSCAPE, 1.5f)
        assertEquals(0.dp, tablet.noticeTextWidth(1079.dp))
        assertEquals(540.dp, tablet.noticeTextWidth(1080.dp))
        assertEquals(840.dp, tablet.noticeTextWidth(2100.dp))
    }

    @Test fun columnsRequireAWideLayoutAndEnoughSpaceInsideThePane() {
        assertFalse(ScreenLayout(599, ORIENTATION_PORTRAIT, 1f).fitsTwoColumns(599.dp, minWidth = 540.dp))
        val phone = ScreenLayout(411, ORIENTATION_LANDSCAPE, .85f)
        assertFalse(phone.fitsTwoColumns(599.dp))
        assertTrue(phone.fitsTwoColumns(600.dp))
        assertTrue(phone.fitsTwoColumns(540.dp, minWidth = 540.dp))
        assertFalse(phone.fitsTwoColumns(575.dp, minWidth = 576.dp))
    }

    @Test fun enlargedTextNeedsMoreRoomWithoutChangingTheBaseTypography() {
        val tablet = ScreenLayout(600, ORIENTATION_PORTRAIT, 1.3f)
        assertEquals(17.sp, tablet.typography.bodyMedium.fontSize)
        assertFalse(tablet.fitsTwoColumns(779.dp))
        assertTrue(tablet.fitsTwoColumns(780.dp))
    }

    @Test fun tabletTypeScalesEveryStyleWithoutChangingOtherAttributes() {
        val phone = Typography()
        val tablet = ScreenLayout(600, ORIENTATION_PORTRAIT, 1f).typography
        val styles = listOf(
            Typography::displayLarge, Typography::displayMedium, Typography::displaySmall,
            Typography::headlineLarge, Typography::headlineMedium, Typography::headlineSmall,
            Typography::titleLarge, Typography::titleMedium, Typography::titleSmall,
            Typography::bodyLarge, Typography::bodyMedium, Typography::bodySmall,
            Typography::labelLarge, Typography::labelMedium, Typography::labelSmall,
        )
        for (style in styles) {
            val original = style.get(phone)
            val scaled = style.get(tablet)
            assertEquals(style.name, original.fontSize * (17f / 14f), scaled.fontSize)
            assertEquals(style.name, original.lineHeight * (17f / 14f), scaled.lineHeight)
            val spacing = original.letterSpacing
            assertEquals(style.name, if (spacing.isSpecified) spacing * (17f / 14f) else spacing, scaled.letterSpacing)
            assertEquals(style.name, original, scaled.copy(
                fontSize = original.fontSize, lineHeight = original.lineHeight, letterSpacing = spacing,
            ))
        }
    }

    @Test fun pagePaddingPreservesSideMarginsAndAllowsDifferentVerticalInsets() {
        assertEquals(16.dp, ScreenPadding)
        val defaults = screenContentPadding()
        assertEquals(0.dp, defaults.calculateTopPadding())
        assertEquals(16.dp, defaults.calculateBottomPadding())
        val summary = screenContentPadding(top = 4.dp, bottom = 8.dp)
        assertEquals(4.dp, summary.calculateTopPadding())
        assertEquals(8.dp, summary.calculateBottomPadding())
        for (padding in listOf(defaults, summary)) {
            for (direction in LayoutDirection.entries) {
                assertEquals(16.dp, padding.calculateLeftPadding(direction))
                assertEquals(16.dp, padding.calculateRightPadding(direction))
            }
        }
    }
}
