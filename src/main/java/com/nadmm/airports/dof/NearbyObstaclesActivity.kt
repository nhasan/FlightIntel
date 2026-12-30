/*
 * FlightIntel for Pilots
 *
 * Copyright 2018-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.dof

import android.os.Bundle
import androidx.activity.compose.setContent
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.data.DatabaseType
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.ui.navigation.SingleScreenHost

/** Only the drawer destination follows the device. Airport visits live in the Airports stack. */
class NearbyObstaclesActivity : ActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FlightIntelTheme {
                SingleScreenHost(DrawerDestination.OBSTACLES, DatabaseType.OBSTACLES) { drawer, _, downloads ->
                    ObstaclesPage(ObstacleSource.Device, drawer, downloads)
                }
            }
        }
    }
}
