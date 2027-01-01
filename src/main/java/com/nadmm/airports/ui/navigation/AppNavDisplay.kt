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

package com.nadmm.airports.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.ViewModelStoreProvider
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay

/** Each host supplies its typed stack and identity. Let NavDisplay handle ordinary predictive Back. */
@Composable
internal fun <T : Any> AppNavDisplay(
    entries: List<T>, stores: ViewModelStoreProvider, onBack: () -> Unit,
    entryProvider: (T) -> NavEntry<T>,
) {
    fun transition() = fadeIn(tween(130, delayMillis = 60)) togetherWith fadeOut(tween(60))
    NavDisplay(
        backStack = entries,
        modifier = Modifier.fillMaxSize(),
        onBack = onBack,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(stores),
        ),
        transitionSpec = { transition() },
        popTransitionSpec = { transition() },
        entryProvider = entryProvider,
    )
}

/** Capture the page's own models until its exit animation finishes, even after a stack pop. */
internal fun <T : Any> appEntry(
    key: T, contentKey: String = key.toString(), content: @Composable () -> Unit,
) = NavEntry(key, contentKey = contentKey) {
    Surface(Modifier.fillMaxSize(), content = content)
}
