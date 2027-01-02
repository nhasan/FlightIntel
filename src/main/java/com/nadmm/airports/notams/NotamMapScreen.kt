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

package com.nadmm.airports.notams

import android.database.sqlite.SQLiteException
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseUnavailableException
import com.nadmm.airports.ui.Feedback
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.NoticeMapPanes
import com.nadmm.airports.ui.NoticeToolbar
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.map.MapBottomSheet
import com.nadmm.airports.ui.map.MapControls
import com.nadmm.airports.ui.map.NoticeRed
import com.nadmm.airports.ui.map.ReferenceBlue
import com.nadmm.airports.ui.map.rememberDetailMapState
import com.nadmm.airports.ui.noticeTextWidth
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.rememberInitialLoad
import com.nadmm.airports.ui.screenSideInsets
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ActivityBase.NotamMapScreen(
    noticeKey: String, state: NotamState, localTime: Boolean, refreshing: Boolean,
    cards: NotamCards, preview: Instant?, interactive: Boolean,
    onBack: () -> Unit, onRefresh: () -> Unit,
) {
    val feed = state as? NotamState.Loaded
    val initial = rememberInitialLoad(state is NotamState.Loading)
    val item = remember(feed, noticeKey) { feed?.mappedNotice(noticeKey) }
    val target = state.target
    val live = Instant.ofEpochMilli(liveTimeMillis())
    val zone = target?.displayZone(localTime)
    var openedVersion by rememberSaveable { mutableStateOf(item?.version) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    val changed = item != null && openedVersion != null && item.version != openedVersion
    LaunchedEffect(item?.version) {
        if (openedVersion == null) openedVersion = item?.version
        if (changed || item == null && feed != null) sheetOpen = false
    }
    val showNotice = {
        openedVersion = item?.version
        sheetOpen = true
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val textWidth = noticeTextWidth()
        val split = textWidth > 0.dp
        Column(Modifier.fillMaxSize()) {
            NoticeToolbar(
                title = item?.let { "NOTAM ${it.number}" } ?: "NOTAM map",
                subtitle = item?.otherLocation ?: target?.mapLabel, detail = target?.navaidType,
                navigate = onBack,
            ) {
                if (item != null && !split) TextButton(onClick = showNotice) { Text("View notice") }
            }
            NotamIndicators(feed, preview, live, zone, retry = onRefresh, refreshing = refreshing)
            when {
                state is NotamState.Loading -> NotamLoading(initial)
                state is NotamState.Failed -> NotamUnavailable(
                    "Couldn’t load NOTAMs. ${state.error}", retry = onRefresh, back = onBack,
                )
                item == null || feed == null -> NotamUnavailable(
                    "This notice or its map is no longer available.", back = onBack,
                )
                else -> {
                    if (changed) {
                        InlineFeedback(
                            "This NOTAM changed. Showing its updated map.",
                            Modifier.windowInsetsPadding(screenSideInsets).padding(start = 16.dp, end = 8.dp),
                            actionLabel = "OK",
                        ) { openedVersion = item.version }
                    }
                    // Keep the scroll, reference lookup and camera with this revision across pane changes.
                    key(item.version) {
                        val scroll = rememberScrollState()
                        val scope = rememberCoroutineScope()
                        val content = @Composable { feedback: Feedback ->
                            NotamContent(
                                item, feed.changes[item.key], feed.target.location, zone,
                                preview ?: live, feedback, cards,
                            )
                        }
                        NoticeMapPanes(textWidth, text = {
                            val feedback = rememberFeedback()
                            Box(Modifier.fillMaxSize()) {
                                Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(12.dp)) {
                                    OutlinedCard { content(feedback) }
                                }
                                FeedbackHost(feedback, Modifier.align(Alignment.BottomCenter))
                            }
                        }) {
                            NotamMap(item, feed.target, refreshing) {
                                if (split) {
                                    openedVersion = item.version
                                    scope.launch { scroll.animateScrollTo(0) }
                                } else showNotice()
                            }
                        }
                        if (!split && sheetOpen && interactive && !changed) {
                            MapBottomSheet(onDismiss = { sheetOpen = false }) {
                                val feedback = rememberFeedback()
                                NotamIndicators(feed, preview, live, zone)
                                Column(
                                    Modifier.weight(1f, fill = false).verticalScroll(scroll)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) { content(feedback) }
                                FeedbackHost(feedback)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityBase.NotamMap(
    item: NotamItem, target: NotamTarget, refreshing: Boolean, showNotice: () -> Unit,
) {
    val entry = LocalLifecycleOwner.current.lifecycle
    val onNotice by rememberUpdatedState(showNotice)
    val map = rememberDetailMapState()
    val density = LocalDensity.current
    val symbols = remember(density) { NotamSymbolRenderer(density.density, NoticeRed, ReferenceBlue) }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val labels = remember(measurer, symbols) { NotamLabelRenderer(measurer, symbols, density.density) }
    val stated = remember(item) { NotamGeometry.statedReference(item.text) }
    var named by rememberSaveable { mutableStateOf<NotamReference?>(null) }
    var resolved by rememberSaveable { mutableStateOf(stated == null) }
    LaunchedEffect(stated) {
        if (stated != null && !resolved) {
            named = try {
                withContext(Dispatchers.IO) {
                    val db = dbManager.getDatabase(DatabaseManager.DB_FADDS)
                        ?: throw DatabaseUnavailableException(DatabaseManager.DB_FADDS)
                    stated.resolve(db)
                }
            } catch (missing: DatabaseUnavailableException) {
                entry.withResumed { showDatabaseUnavailable() }
                throw missing
            } catch (_: SQLiteException) {
                null
            }
            resolved = true
        }
    }
    MapControls(
        recenter = map::recenter, recenterLabel = "Fit NOTAM and references",
        legendLabel = "NOTAM map legend", legend = { NotamLegend(symbols, it) },
        mapKey = labels, refreshing = refreshing,
        factory = { context, viewport ->
            val airport = target.airport?.let { NotamReference(target.location, it, airport = true) }
            NotamMapView(context, viewport, map, item, airport, stated, symbols, labels) { onNotice() }
        },
        update = { it.show(resolved, named) },
    )
}
