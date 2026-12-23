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

package com.nadmm.airports.wx.sigmet

import com.nadmm.airports.wx.gfa.GfaForecast
import com.nadmm.airports.wx.gfa.GfaLayer
import com.nadmm.airports.wx.gfa.GfaRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SigmetCategoryTest {
    @Test fun categoryOrderMatchesTheExistingAwcProductsAndCache() {
        val categories = SigmetCategory.entries
        assertEquals(listOf("All", "Convective", "Icing", "IFR", "Turbulence"), categories.map { it.label })
        assertEquals("All active SIGMETs", categories.first().description)
        assertEquals("Convective SIGMETs and Outlooks", SigmetCategory.CONVECTIVE.description)
        for ([category, code] in categories.zip(listOf("all", "cb", "ic", "if", "tb"))) {
            assertEquals("sigmet_$code.gif", category.fileName)
            assertEquals("wx/airsigmet", category.product.cacheDirectory)
            assertEquals("/data/products/sigmet/sigmet_$code.gif", category.path)
        }
    }

    @Test fun sharesTheViewportAcrossCategoriesAndWithinEachGfaRegion() {
        assertEquals(1, SigmetCategory.entries.map { it.zoomKey }.distinct().size)
        val us = GfaForecast()
        assertEquals(us.zoomKey, us.copy(layer = GfaLayer.SURFACE, hour = 12).zoomKey)
        assertNotEquals(us.zoomKey, us.copy(region = GfaRegion.NORTHWEST).zoomKey)
    }

    @Test fun decoderAcceptsOnlyTheExpectedFormatAndBoundedImageSize() {
        val sigmet = SigmetCategory.ALL.product
        val gfa = GfaForecast().product
        assertTrue(sigmet.accepts("image/gif", 1000, 720))
        assertTrue(gfa.accepts("image/png", 1500, 1050))
        assertFalse(sigmet.accepts("image/png", 1000, 720))
        assertFalse(gfa.accepts("image/gif", 1500, 1050))
        assertFalse(sigmet.accepts("text/html", 1000, 720))
        assertFalse(sigmet.accepts("image/gif", 0, 0))
        assertFalse(sigmet.accepts("image/gif", 65536, 65536))
    }
}
