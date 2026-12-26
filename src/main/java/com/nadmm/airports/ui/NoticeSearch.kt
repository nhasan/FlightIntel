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

package com.nadmm.airports.ui

import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.view.MenuProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import com.nadmm.airports.R

/** Keep Search and Refresh in the same order on the TFR and NOTAM screens. */
internal fun Fragment.addNoticeMenu(toggleSearch: () -> Unit, refresh: () -> Unit) {
    requireActivity().addMenuProvider(object : MenuProvider {
        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
            menuInflater.inflate(R.menu.notice_menu, menu)
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
            when (menuItem.itemId) {
                R.id.menu_notice_search -> toggleSearch()
                R.id.menu_notice_refresh -> refresh()
                else -> return false
            }
            return true
        }
    }, viewLifecycleOwner, Lifecycle.State.RESUMED)
}

/** Compose counterpart to the TFR menu, using the same actions and order. */
@Composable
internal fun NoticeActions(
    searchOpen: Boolean, toggleSearch: () -> Unit, refreshEnabled: Boolean, refresh: () -> Unit,
) {
    IconButton(onClick = toggleSearch) {
        Icon(
            painterResource(R.drawable.ic_outline_search_24),
            if (searchOpen) "Close search" else stringResource(R.string.search),
        )
    }
    IconButton(onClick = refresh, enabled = refreshEnabled) {
        Icon(painterResource(R.drawable.ic_outline_refresh_24), stringResource(R.string.refresh))
    }
}

@Composable
internal fun NoticeSearchField(
    label: String,
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    val requester = remember { FocusRequester() }
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = dimensionResource(R.dimen.item_padding))
            .focusRequester(requester),
        label = { Text(label) },
        trailingIcon = {
            IconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.ic_cancel_24), contentDescription = "Close search")
            }
        },
        singleLine = true,
    )
    // Request the keyboard on opening, never when restoring results after rotation or a map visit.
    var opening by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(requester) {
        if (opening) {
            opening = false
            requester.requestFocus()
        }
    }
}
