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

package com.nadmm.airports.ui.map

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapControlLayoutTest {
    private val portrait = Rect(0f, 0f, 400f, 600f)
    private val buttons = mapActionBounds(portrait)

    @Test fun pairedControlsStackAboveTheScaleInPortraitAndOnTablets() {
        val layout = mapControlLayout(portrait)
        assertFalse(layout.horizontal)
        assertTrue(layout.showZoom)
        assertEquals(Rect(340f, 362f, 388f, 562f), layout.bounds)
        val tablet = Rect(36f, 0f, 1080f, 680f)
        val normal = mapControlLayout(tablet)
        assertEquals(Rect(1020f, 442f, 1068f, 642f), normal.bounds)
        assertEquals(normal, mapControlLayout(tablet, popup = true))
    }

    @Test fun shortLandscapeMapsKeepFullTargetsInsideTheSafeArea() {
        val short = Rect(36f, 0f, 700f, 80f)
        assertEquals(Rect(488f, 0f, 688f, 48f), mapActionBounds(short))
        assertEquals(212f, mapScaleShift(short.width, short.height))
        assertEquals(0f, mapScaleShift(short.width, 86f))
        assertEquals(Rect(488f, 34f, 688f, 82f), mapActionBounds(short.copy(bottom = 120f)))
        assertEquals(Rect(488f, 200f, 688f, 248f), mapActionBounds(short.copy(bottom = 286f)))
        assertTrue(mapControlLayout(short).horizontal)
    }

    @Test fun aPhoneCardReclaimsTheZoomSpaceAndKeepsTheOtherTwoActions() {
        assertEquals(Rect(340f, 466f, 388f, 562f), mapActionBounds(portrait, popup = true))
        val landscape = Rect(36f, 0f, 700f, 80f)
        assertEquals(Rect(592f, 0f, 688f, 48f), mapActionBounds(landscape, popup = true))
        assertFalse(mapControlLayout(landscape, popup = true).showZoom)
        assertEquals(Rect(640f, 0f, 688f, 96f), mapActionBounds(landscape.copy(bottom = 134f), popup = true))
    }

    @Test fun narrowWindowsStackHorizontalPairsWhenThereIsRoom() {
        val inset = Rect(25f, 10f, 220f, 180f)
        val short = mapControlLayout(inset)
        assertTrue(short.horizontal && short.showZoom)
        assertEquals(Rect(112f, 38f, 208f, 142f), short.bounds)
        val smaller = mapControlLayout(inset.copy(bottom = 120f))
        assertFalse(smaller.showZoom)
        assertEquals(Rect(112f, 34f, 208f, 82f), smaller.bounds)
    }

    @Test fun feedbackAvoidsTheScaleAndButtonsInsideTheSafeViewport() {
        val landscape = Rect(36f, 0f, 700f, 150f)
        val narrow = Rect(16f, 0f, 336f, 210f)
        assertEquals(Rect(0f, 0f, 340f, 562f), mapFeedbackBounds(portrait))
        assertEquals(Rect(36f, 0f, 488f, 112f), mapFeedbackBounds(landscape))
        assertEquals(narrow.copy(bottom = mapActionBounds(narrow).top), mapFeedbackBounds(narrow))
        for (viewport in listOf(portrait, landscape, narrow)) {
            assertFalse(mapFeedbackBounds(viewport).overlaps(mapActionBounds(viewport)))
        }
    }

    @Test fun theScaleStripIsUnavailableToReferenceAndHeightLabelsAtAnyDensity() {
        val safe = Rect(16f, 0f, 800f, 900f)
        val labels = safe.mapLabelArea(2f)
        assertEquals(824f, labels.bottom)
        assertEquals(40f, mapLabelLeft(80f, 80f, 800f, 824f, labels, buttons))
        assertNull(mapLabelLeft(80f, 80f, 800f, 825f, labels, buttons))
        assertNull(obstacleLabelLeft(80f, 12f, 80f, 800f, 825f, labels, buttons))
        assertEquals(0f, safe.copy(bottom = 70f).mapLabelArea(2f).height)
    }

    @Test fun referenceLabelsStayNearTheirPointAndClearOfTheControls() {
        val safe = portrait.copy(left = 25f)
        fun left(x: Float, y: Float) = mapLabelLeft(x, 60f, y, y + 20f, safe, buttons)
        assertEquals(300f, left(330f, 300f))
        assertEquals(280f, left(330f, 400f))
        assertEquals(25f, left(30f, 400f))
        assertNull(left(365f, 400f))
        assertNull(left(20f, 200f))
    }

    @Test fun obstacleHeightsCanSwitchSidesOrDisappearWhenNeitherSideFits() {
        fun left(x: Float, y: Float, width: Float) =
            obstacleLabelLeft(x, 12f, width, y, y + 20f, portrait, buttons)
        assertEquals(322f, left(310f, 300f, 65f))
        assertEquals(233f, left(310f, 400f, 65f))
        assertEquals(313f, left(390f, 300f, 65f))
        assertNull(left(175f, 400f, 175f))
    }
}
