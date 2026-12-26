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

package com.nadmm.airports.data

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.FlightIntel
import com.nadmm.airports.ui.FlightIntelTheme

class DownloadActivity : ActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FlightIntelTheme {
                DownloadScreen(
                    model = viewModel(),
                    setup = intent.getBooleanExtra(SETUP, false),
                    localTime = prefShowLocalTime,
                    back = ::finish,
                    onContinue = {
                        startActivity(Intent(this, FlightIntel::class.java))
                        finish()
                    },
                )
            }
        }
    }

    companion object {
        private const val SETUP = "setup"
        fun setupIntent(context: Context) = Intent(context, DownloadActivity::class.java).putExtra(SETUP, true)
    }
}
