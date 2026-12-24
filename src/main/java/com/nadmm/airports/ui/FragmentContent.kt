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

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import com.nadmm.airports.R

/**
 * Create a view for a fragment's onCreateView or fill an existing [host] in
 * its layout. The composition lasts as long as the fragment's view.
 */
fun Fragment.composeView(
    host: ComposeView = ComposeView(requireContext()), content: @Composable () -> Unit,
) = host.apply {
    setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
    setContent { FlightIntelTheme(content) }
}

/** The insets a fragment's content keeps clear of: the app bar takes care of the top */
internal val fragmentInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)

/** Controls above a map avoid side bars and cutouts without reserving space for the navigation bar. */
internal val fragmentSideInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)

/**
 * A fragment's content as a column that scrolls, padded like the views'
 * screens. Its scrolling lifts and hides the activity's app bar as a view
 * would, and it keeps clear of the navigation bar and the keyboard.
 */
@Composable
fun FragmentColumn(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection())
            .windowInsetsPadding(fragmentInsets)
            .verticalScroll(scrollState)
            .padding(dimensionResource(R.dimen.item_padding)),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.item_padding)),
        content = content,
    )
}

/** One choice in a [MenuList] */
class MenuEntry(
    val title: String,
    val summary: String,
    @param:DrawableRes val icon: Int? = null,
    val onClick: () -> Unit,
)

/** A fragment's content as a list of choices, each with a title and what it is for */
@Composable
fun MenuList(entries: List<MenuEntry>, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier
            .fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection()),
        contentPadding = fragmentInsets.asPaddingValues(),
    ) {
        items(entries) { entry ->
            ListItem(
                headlineContent = { Text(entry.title) },
                modifier = Modifier.clickable(onClick = entry.onClick),
                supportingContent = { Text(entry.summary) },
                leadingContent = entry.icon?.let {
                    { Icon(painterResource(it), contentDescription = null, Modifier.size(40.dp)) }
                },
            )
        }
    }
}
