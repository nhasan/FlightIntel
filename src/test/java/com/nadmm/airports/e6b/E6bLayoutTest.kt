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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package com.nadmm.airports.e6b

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import android.content.res.Configuration.ORIENTATION_PORTRAIT
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.ScreenLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class E6bLayoutTest {
    @Test fun bothTabletOrientationsReserveRoomForTheToolAndBoundTheCatalog() {
        for (orientation in listOf(ORIENTATION_PORTRAIT, ORIENTATION_LANDSCAPE)) {
            val tablet = ScreenLayout(600, orientation, 1f)
            assertNull(tablet.e6bCatalogWidth(599.dp))
            assertEquals(240.dp, tablet.e6bCatalogWidth(600.dp))
            assertEquals(280.dp, tablet.e6bCatalogWidth(800.dp))
            assertEquals(320.dp, tablet.e6bCatalogWidth(960.dp))
            assertEquals(360.dp, tablet.e6bCatalogWidth(1400.dp))
        }
    }

    @Test fun enlargedTextAndResizingUseTheAvailablePaneWidth() {
        val tablet = ScreenLayout(800, ORIENTATION_PORTRAIT, 1.5f)
        assertNull(tablet.e6bCatalogWidth(899.dp))
        assertEquals(360.dp, tablet.e6bCatalogWidth(900.dp))
        assertFalse(tablet.e6bPairFields(839.dp, 4))
        assertTrue(tablet.e6bPairFields(840.dp, 4))
        assertFalse(tablet.e6bSideBySide(1079.dp))
        assertTrue(tablet.e6bSideBySide(1080.dp))
    }

    @Test fun tabletPairsInputsOnlyWhenTheInputColumnHasRoom() {
        val tablet = ScreenLayout(800, ORIENTATION_LANDSCAPE, 1f)
        assertFalse(tablet.e6bPairFields(520.dp, 4))
        assertTrue(tablet.e6bPairFields(640.dp, 4))
        assertFalse(tablet.e6bSideBySide(640.dp))
        assertTrue(tablet.e6bSideBySide(720.dp))
        assertFalse(tablet.e6bPairFields(720.dp, 4))
        assertTrue(tablet.e6bPairFields(960.dp, 4))
        assertFalse(tablet.e6bPairFields(960.dp, 2))
    }

    @Test fun landscapePhoneKeepsOneToolAndItsExistingInputAndResultColumns() {
        val phone = ScreenLayout(411, ORIENTATION_LANDSCAPE, 1f)
        assertNull(phone.e6bCatalogWidth(900.dp))
        assertFalse(phone.e6bSideBySide(599.dp))
        assertTrue(phone.e6bSideBySide(600.dp))
        assertFalse(phone.e6bPairFields(819.dp, 4))
        assertTrue(phone.e6bPairFields(820.dp, 4))
    }
}
