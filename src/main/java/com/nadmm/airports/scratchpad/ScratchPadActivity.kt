/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.scratchpad

import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.ui.platform.ComposeView
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.ui.FlightIntelTheme

class ScratchPadActivity : ActivityBase() {
    private val model: ScratchPadViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_compose_drawer)
        findViewById<ComposeView>(R.id.compose_view).setContent {
            FlightIntelTheme {
                ScratchPadScreen(model, openDrawer = ::openNavDrawer, share = { startActivity(it) })
            }
        }
    }

    override fun onPause() {
        model.flush()
        super.onPause()
    }

    override val selfNavDrawerItem: Int
        get() = R.id.navdrawer_scratchpad
}
