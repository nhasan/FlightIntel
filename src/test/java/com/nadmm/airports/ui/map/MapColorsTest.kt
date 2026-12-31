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

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class MapColorsTest {
    @Test fun searchRingsAndNoticeConnectorsKeepTheSameBlue() {
        assertEquals(Color(0xFF64B5F6), DashedLineColor)
    }

    @Test fun noticeAndReferenceKeepTheirOriginalMapColors() {
        assertEquals(Color(0xFFD32F2F), NoticeRed)
        assertEquals(Color(0xFF1565C0), ReferenceBlue)
    }
}
