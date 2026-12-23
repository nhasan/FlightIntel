/*
 * FlightIntel for Pilots
 *
 * Copyright 2023-2026 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.datis

import android.content.ClipData
import android.content.ClipboardManager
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
import com.nadmm.airports.utils.TimeUtils

class DatisFragment : FragmentBase() {
    private val model: DatisViewModel by viewModels()
    private var localTime by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ): View = composeView {
        val state by model.state.collectAsStateWithLifecycle()
        LaunchedEffect(state.feed, state.failed, localTime) {
            val title = model.location?.let { "$it D-ATIS" } ?: getString(R.string.datis_details)
            val checked = state.feed?.let {
                val label = if (state.failed) "Saved" else "Fetched"
                "$label ${TimeUtils.formatDateTime(activityBase, it.fetchedAt)}"
            }
            activityBase.setActionBarTitle(title, checked)
        }
        DatisScreen(
            state = state,
            localTime = localTime,
            onRefresh = model::refresh,
            onCopy = ::copyReport,
            onShare = ::shareReport,
        )
    }

    override fun requestDataRefresh() = model.refresh()

    override fun onResume() {
        super.onResume()
        localTime = activityBase.prefShowLocalTime
    }

    @Suppress("UsePropertyAccessSyntax")
    private fun copyReport(text: String) {
        requireContext().getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("D-ATIS", text))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(requireContext(), "D-ATIS copied", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareReport(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, "Share D-ATIS"))
    }
}
