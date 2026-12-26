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

package com.nadmm.airports.notams

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.ui.FlightIntelTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Airport and navaid entry points share one Compose list, toolbar and refresh path. */
abstract class NotamListActivity : ActivityBase() {
    private val model: NotamViewModel by viewModels()
    private var localTime by mutableStateOf(false)

    internal abstract fun resolveTarget(): NotamTarget?

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (model.state.value.target == null) open()
        setContent {
            FlightIntelTheme {
                val state by model.state.collectAsStateWithLifecycle()
                val refreshing by model.refreshing.collectAsStateWithLifecycle()
                NotamScreen(
                    state, localTime, refreshing,
                    onBack = ::finish,
                    onRefresh = { if (state.target == null) open() else model.refresh() },
                    onShowMap = { startActivity(NotamMapActivity.intent(this, it)) },
                )
            }
        }
    }

    private fun open() {
        lifecycleScope.launch {
            model.start(withContext(Dispatchers.IO) { resolveTarget() })
        }
    }

    override fun onResume() {
        super.onResume()
        localTime = prefShowLocalTime
    }
}
