/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.nadmm.airports.about.DisclaimerScreen
import com.nadmm.airports.settings.FlightSettings
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.ui.FlightIntelTheme

class DisclaimerActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            FlightIntelTheme {
                DisclaimerScreen(::decide)
            }
        }
    }

    private fun decide(agreed: Boolean) {
        if (isFinishing) return
        FlightSettings(flightPreferences).disclaimerAgreed = agreed
        if (agreed) startActivity(Intent(this, FlightIntel::class.java))
        finish()
    }
}
