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

package com.nadmm.airports.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class FavoriteActionsTest {
    @Test fun retryKeepsTheRequestedOperationAndTheExactSiteOrIssuingStation() {
        for (change in listOf(
            FavoriteChange("13994.*A", "KTTN", true),
            FavoriteChange("13994.*A", "KTTN", false),
            FavoriteChange("KPHL", "KPHL", true),
            FavoriteChange("KPHL", "KPHL", false),
        )) {
            assertSame(change, change.followUp(success = false, allowUndo = true))
            assertSame(change, change.followUp(success = false, allowUndo = false))
        }
    }

    @Test fun onlySuccessfulListAndMapRemovalsOfferToAddTheSameFavoriteBack() {
        val removed = FavoriteChange("13994.*A", "KTTN", false)
        val restore = removed.copy(favorite = true)
        assertEquals(restore, removed.followUp(success = true, allowUndo = true))
        assertNull(removed.followUp(success = true, allowUndo = false))
        assertNull(restore.followUp(success = true, allowUndo = true))
        assertSame(restore, restore.followUp(success = false, allowUndo = true))
    }
}
