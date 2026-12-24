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

package com.nadmm.airports.afd.communications

import android.content.ActivityNotFoundException
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Companion.DB_FADDS
import com.nadmm.airports.ui.composeView
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.utils.UiUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface CommunicationsState {
    data object Loading : CommunicationsState
    data object Unavailable : CommunicationsState
}

internal class CommunicationsViewModel : ViewModel() {
    private val page = MutableStateFlow<CommunicationsState>(CommunicationsState.Loading)
    val state = page.asStateFlow()

    suspend fun load(query: () -> Communications?) {
        if (page.value is Communications) return
        page.value = CommunicationsState.Loading
        page.value = try {
            withContext(Dispatchers.IO) { query() } ?: CommunicationsState.Unavailable
        } catch (_: SQLiteException) {
            CommunicationsState.Unavailable
        }
    }
}

class CommunicationsFragment : FragmentBase() {
    private val model: CommunicationsViewModel by viewModels()
    private var localTime by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ) = composeView {
        val state by model.state.collectAsStateWithLifecycle()
        when (val page = state) {
            is Communications -> CommunicationsScreen(
                page, arguments?.getBoolean(START_CONTACTS) == true, localTime, ::dial,
            )
            else -> Column(
                Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                if (page == CommunicationsState.Loading) CircularProgressIndicator()
                else {
                    Text("Communications unavailable.")
                    TextButton(onClick = ::requestDetails) { Text("Retry") }
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val config = resources.configuration
        val compact = config.screenWidthDp - 112 < 170 * config.fontScale
        setActionBarTitle(if (compact) "Comms" else getString(R.string.communications), "")
        requestDetails()
    }

    override fun onStart() {
        super.onStart()
        localTime = activityBase.prefShowLocalTime
    }

    private fun requestDetails() {
        val site = arguments?.getString(Airports.SITE_NUMBER).orEmpty()
        viewLifecycleOwner.lifecycleScope.launch {
            model.load {
                if (site.isBlank()) return@load null
                getAirportDetails(site)?.use { getDatabase(DB_FADDS).communications(it) }
            }
        }
    }

    private fun dial(number: String) {
        try {
            startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
        } catch (_: ActivityNotFoundException) {
            UiUtils.showToast(requireContext(), "No phone app available.")
        }
    }

    internal companion object {
        const val START_CONTACTS = "start_contacts"
    }
}
