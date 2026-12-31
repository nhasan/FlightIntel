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

package com.nadmm.airports.tfr

import androidx.compose.ui.graphics.Color
import com.nadmm.airports.ui.map.NoticeRed

internal val TfrStatus.mapColor: Color
    get() = when (this) {
        TfrStatus.ACTIVE -> NoticeRed
        TfrStatus.UPCOMING -> Color(0xFF805295)
        TfrStatus.CHECK -> Color(0xFFB45D08)
        TfrStatus.EXPIRED -> Color.Gray
    }
