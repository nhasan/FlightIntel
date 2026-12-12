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

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.ui.composeView
import java.time.ZoneId

/**
 * A screen of NOTAMs at one location. Subclasses find the location, and
 * call [showNotams] with it.
 */
abstract class NotamFragmentBase : FragmentBase() {
    private val model: NotamViewModel by viewModels()
    private var listScrolledDown = false
    // The setting may change in Settings while this screen is behind it
    private var showLocalTime by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = composeView {
        val state by model.state.collectAsStateWithLifecycle()
        val refreshing by model.refreshing.collectAsStateWithLifecycle()
        LaunchedEffect(refreshing) { isRefreshing = refreshing }
        LaunchedEffect(state) {
            (state as? NotamState.Loaded)?.let {
                setActionBarSubtitle(resources.getQuantityString(R.plurals.notams_found, it.items.size, it.items.size))
            }
        }
        NotamScreen(
            state,
            onRetry = model::refresh,
            onCopy = ::copy,
            onShare = ::share,
            showLocalTime = showLocalTime,
            onScrolledDown = { listScrolledDown = it },
        )
    }

    override fun canSwipeRefreshChildScrollUp() = listScrolledDown

    override fun onResume() {
        super.onResume()
        showLocalTime = activityBase.prefShowLocalTime
    }

    /**
     * Shows the NOTAMs at [location], only those about [subjects] when given.
     * [zone] is where their local times are, when the setting asks for them.
     */
    protected fun showNotams(location: String, zone: ZoneId?, subjects: Set<NotamSubject>? = null) {
        model.start(location, zone, subjects)
    }

    override fun isRefreshable() = true

    override fun requestDataRefresh() = model.refresh()

    private fun copy(text: String) {
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("NOTAM", text))
        // Android 13 shows its own confirmation
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(requireContext(), "NOTAM copied", Toast.LENGTH_SHORT).show()
        }
    }

    private fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, "Share NOTAM"))
    }
}
