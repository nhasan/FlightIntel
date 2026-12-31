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

package com.nadmm.airports.clocks

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.keepScreenOnIf
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.ui.navigation.LocalDrawerOpen
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.screenSideInsets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Page(val title: String) {
    TIME("Time"), STOPWATCH("Stopwatch"), COUNTDOWN("Countdown"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClocksScreen(model: ClocksViewModel, openDrawer: () -> Unit, leave: (DrawerDestination?) -> Unit) {
    val preferences by model.clocks.collectAsStateWithLifecycle()
    val watch by model.stopwatch.collectAsStateWithLifecycle()
    val countdown by model.countdown.collectAsStateWithLifecycle()
    val undo by model.undo.collectAsStateWithLifecycle()
    val destination by model.pendingExit.collectAsStateWithLifecycle()
    val pager = rememberPagerState { Page.entries.size }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val feedback = rememberFeedback()
    val page = Page.entries[pager.currentPage]
    val now = elapsedTime(page, watch, countdown)
    val phase by remember(countdown, now) { derivedStateOf { countdown.phase(now.longValue) } }

    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle == Lifecycle.State.RESUMED
    BackHandler(
        enabled = resumed && !LocalDrawerOpen.current && destination == null &&
            needsClockExitConfirmation(watch, phase),
    ) {
        // The countdown can finish between the last frame and the Back event.
        if (!model.confirmExit(null)) leave(null)
    }
    LaunchedEffect(page) {
        if (page != Page.COUNTDOWN) focus.clearFocus()
    }
    LaunchedEffect(undo) {
        if (undo != null) {
            model.finishUndo(feedback.awaitUndo("Stopwatch reset"))
        }
    }

    Scaffold(
        modifier = Modifier.keepScreenOnIf(resumed && (watch.active || countdown.active)),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.clocks)) },
                    navigationIcon = {
                        IconButton(onClick = {
                            focus.clearFocus()
                            openDrawer()
                        }) {
                            Icon(painterResource(R.drawable.ic_outline_menu_24), stringResource(R.string.drawer_open))
                        }
                    },
                    actions = {
                        if (phase == CountdownPhase.FINISHED && page != Page.COUNTDOWN) {
                            TextButton(
                                onClick = { scope.launch { pager.animateScrollToPage(Page.COUNTDOWN.ordinal) } },
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            ) { Text("Time up", color = MaterialTheme.colorScheme.error) }
                        }
                    },
                )
                ClockTabs(page, watch.running, phase) { index ->
                    focus.clearFocus()
                    scope.launch { pager.animateScrollToPage(index) }
                }
            }
        },
        snackbarHost = { FeedbackHost(feedback) },
    ) { padding ->
        HorizontalPager(
            pager, modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
        ) { index ->
            when (Page.entries[index]) {
                Page.TIME -> TimeScreen(preferences)
                Page.STOPWATCH -> StopwatchScreen(watch, now, model)
                Page.COUNTDOWN -> CountdownScreen(countdown, phase, now, preferences.localFirst, model)
            }
        }
    }

    if (destination != null) {
        AlertDialog(
            onDismissRequest = model::cancelExit,
            title = { Text("Leave Clocks?") },
            text = {
                Text(when {
                    watch.active && phase.needsConfirmation ->
                        "Both timers will stop and the stopwatch history will be cleared."
                    watch.active -> "The stopwatch time and any recorded legs will be cleared."
                    else -> "The countdown will stop. Your set duration will be kept."
                })
            },
            confirmButton = {
                TextButton(onClick = {
                    if (resumed) model.takeExit()?.let { leave(it.destination) }
                }) { Text("Stop and leave") }
            },
            dismissButton = { TextButton(onClick = model::cancelExit) { Text("Stay") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClockTabs(current: Page, running: Boolean, phase: CountdownPhase, select: (Int) -> Unit) {
    val tabs: @Composable () -> Unit = {
        for (page in Page.entries) {
            val active = when (page) {
                Page.TIME -> false
                Page.STOPWATCH -> running
                Page.COUNTDOWN -> phase == CountdownPhase.RUNNING
            }
            Tab(
                selected = current == page,
                onClick = { select(page.ordinal) },
                modifier = Modifier.semantics { if (active) stateDescription = "Running" },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                text = {
                    Box {
                        Text(page.title, maxLines = 1)
                        if (active) {
                            Box(Modifier.align(Alignment.TopEnd).offset(x = 8.dp).size(6.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape))
                        }
                    }
                },
            )
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().windowInsetsPadding(screenSideInsets)) {
        if (maxWidth < 336.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) {
            PrimaryScrollableTabRow(current.ordinal, edgePadding = 4.dp, tabs = tabs)
        } else {
            PrimaryTabRow(current.ordinal, tabs = tabs)
        }
    }
}

/** Only the visible timer needs tenths. On other tabs wake once for the countdown deadline. */
@Composable
private fun elapsedTime(page: Page, watch: Stopwatch, countdown: Countdown): LongState {
    val owner = LocalLifecycleOwner.current
    val now = remember(watch.running, countdown, page) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(owner, now) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val sample = SystemClock.elapsedRealtime()
                now.longValue = sample
                val remaining = countdown.takeIf { it.phase(sample) == CountdownPhase.RUNNING }?.remaining(sample)
                val next = when {
                    page == Page.STOPWATCH && watch.running -> 100 - watch.elapsed(sample) % 100
                    page == Page.COUNTDOWN && remaining != null -> (remaining - 1) % 100 + 1
                    else -> remaining ?: break
                }
                delay(minOf(next, remaining ?: next))
            }
        }
    }
    return now
}
