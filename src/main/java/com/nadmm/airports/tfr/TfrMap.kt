/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import android.location.Location
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.ui.map.MapControls
import com.nadmm.airports.utils.OsmMaps
import kotlinx.coroutines.launch
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

internal class TfrCamera(val center: GeoPoint, val zoom: Double)

internal class TfrPick(val matches: List<TfrHit>, val tapX: Float, val tapY: Float) {
    var page by mutableIntStateOf(0)
    val current get() = matches[page]
}

/** Retain browsing state across tab switches and rotation without retaining the map view. */
internal class TfrMapState {
    var camera: TfrCamera? = null
    var pick by mutableStateOf<TfrPick?>(null)
    var fitRequest by mutableIntStateOf(0)
        private set

    fun reset(forceFit: Boolean = false) {
        // A new search can return exactly the same rows after the user panned away.
        if (forceFit || camera != null) fitRequest++
        camera = null
        pick = null
    }
}

/** Count each notice once and use only areas relevant to this search and preview. */
internal fun List<TfrRow>.mappedAt(now: Long) = filter { row ->
    row.shapes.any { row.tfr.schedules(it).timingAt(now).status != TfrStatus.EXPIRED }
}

@Composable
internal fun TfrMap(
    activity: ActivityBase,
    mapped: List<TfrRow>,
    airport: String?,
    location: Location?,
    state: TfrMapState,
    now: Long,
    open: (Tfr) -> Unit,
) {
    var offlineHeight by remember { mutableIntStateOf(0) }
    val pick = state.pick
    LaunchedEffect(mapped, pick, now) {
        if (pick != null && pick.matches.any { it.row !in mapped || it.timingAt(now).status == TfrStatus.EXPIRED }) {
            state.pick = null
        }
    }
    Box(Modifier.fillMaxSize()) {
        key(mapped) {
            TfrMapView(activity, Modifier.fillMaxSize(), onOfflineHeight = { offlineHeight = it }, update = {
                updateOverview(state, pick?.current, now)
            }) {
                drawOverview(mapped, airport, location?.let(::GeoPoint), state)
            }
        }
        MapControls(
            recenter = { state.reset(forceFit = true) },
            offlineHeight = offlineHeight,
            recenterLabel = if (airport == null) "Fit matching TFRs" else "Fit TFRs near $airport",
            legendLabel = "TFR map legend",
            legend = { TfrLegend(airport, it) },
        ) { buttons ->
            AnimatedContent(
                targetState = pick,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(90)) },
                label = "TFR selection",
            ) { selected ->
                if (selected != null) TfrPopup(activity, selected, buttons, now, open)
            }
        }
    }
}

/** Available card space in dp inside the same safe map area as the controls and tap fractions. */
internal fun tfrPopupBounds(width: Float, height: Float, buttons: Rect, tapX: Float, tapY: Float): Rect {
    val gap = 8f
    val bottom = (height - 38f).coerceAtLeast(gap) // Scale and attribution
    val beside = buttons.left - gap
    val y = height * tapY
    if (width > height && width >= 500f) {
        // On a short map put the card on the opposite side, clear of the buttons.
        val right = tapX < 0.5f
        val end = if (right) beside else width / 2 - gap
        val start = if (right) maxOf(width / 2 + gap, end - 480f) else gap
        return Rect(start, gap, minOf(end, start + 480f), bottom)
    }

    fun space(left: Float, right: Float, limit: Float): Rect {
        val above = minOf(y - 16f, limit)
        val below = maxOf(y + 16f, gap)
        return if (above - gap >= limit - below) Rect(left, gap, right, maxOf(above, gap))
        else Rect(left, below, right, limit)
    }
    val left = maxOf(gap, (width - 480f) / 2)
    val right = maxOf(left, width - left)
    if (right <= beside) return space(left, right, bottom)
    // Prefer a full-width card above the controls. When that leaves too little height,
    // trade a column of space on the right for more readable, scrollable content.
    val stacked = space(left, right, buttons.top - gap)
    if (stacked.height >= 180f || beside <= left) return stacked
    val narrow = space(left, beside, bottom)
    return if (narrow.height > stacked.height) narrow else stacked
}

@Composable
private fun TfrPopup(activity: ActivityBase, pick: TfrPick, buttons: Rect, now: Long, open: (Tfr) -> Unit) {
    val pager = rememberPagerState(initialPage = pick.page) { pick.matches.size }
    LaunchedEffect(pager.currentPage) { pick.page = pager.currentPage }
    Surface(
        modifier = Modifier
            .layout { measurable, constraints ->
                val height = constraints.maxHeight
                val width = constraints.maxWidth
                val room = tfrPopupBounds(width / density, height / density, buttons, pick.tapX, pick.tapY)
                val card = measurable.measure(constraints.copy(
                    minWidth = 0, minHeight = 0,
                    maxWidth = room.width.dp.roundToPx(), maxHeight = room.height.dp.roundToPx(),
                ))
                layout(width, height) {
                    val y = if (room.bottom < pick.tapY * height / density) room.top.dp.roundToPx()
                        else room.bottom.dp.roundToPx() - card.height
                    card.place(room.left.dp.roundToPx(), y)
                }
            }
            .fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = OsmMaps.POPUP_BACKGROUND_ALPHA),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        BoxWithConstraints {
            // Stack the controls above the card only when it leaves room to read it.
            val short = maxHeight < 160.dp && maxWidth >= 280.dp
            val content = @Composable {
                if (pager.pageCount > 1) OverlapControls(pager, short)
                HorizontalPager(
                    state = pager,
                    // Measure the overlapping cards together so shorter notices don't move the arrows.
                    beyondViewportPageCount = pick.matches.lastIndex,
                    verticalAlignment = Alignment.Top,
                ) { index ->
                    val hit = pick.matches[index]
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        TfrCard(activity, hit.row, now, hit, containerColor = Color.Transparent) {
                            open(hit.row.tfr)
                        }
                    }
                }
            }
            if (short) Row(verticalAlignment = Alignment.CenterVertically) { content() }
            else Column { content() }
        }
    }
}

@Composable
private fun OverlapControls(pager: PagerState, short: Boolean) {
    val scope = rememberCoroutineScope()
    val count = "${pager.currentPage + 1} of ${pager.pageCount}"
    Column(
        modifier = if (short) Modifier else Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (short) Text(count, style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(enabled = pager.currentPage > 0, onClick = {
                scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
            }) {
                Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Previous TFR")
            }
            if (!short) Text(count, Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelLarge)
            IconButton(enabled = pager.currentPage < pager.pageCount - 1, onClick = {
                scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }) {
                Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Next TFR", Modifier.rotate(180f))
            }
        }
    }
}

private class MapContainer(activity: ActivityBase) : FrameLayout(activity) {
    val map = MapView(activity)
    val renderer = TfrMapRenderer(map, activity)
}

/** Keep the same osmdroid instance through taps, paging and clock changes. */
@Composable
internal fun TfrMapView(
    activity: ActivityBase,
    modifier: Modifier,
    onOfflineHeight: ((Int) -> Unit)? = null,
    update: TfrMapRenderer.() -> Unit = {},
    setup: TfrMapRenderer.() -> Unit,
) {
    val owner = rememberLifecycleOwner()
    AndroidView(
        modifier = modifier,
        factory = { context ->
            OsmMaps.configure(context)
            MapContainer(activity).apply {
                addView(map)
                OsmMaps.setUp(map)
                renderer.setup()
                OsmMaps.showWhenOffline(map, owner)
                if (onOfflineHeight != null) {
                    map.addOnLayoutChangeListener { _, _, top, _, _, _, _, _, _ -> onOfflineHeight(top) }
                }
                owner.lifecycle.addObserver(object : DefaultLifecycleObserver {
                    override fun onResume(owner: LifecycleOwner) = map.onResume()
                    override fun onPause(owner: LifecycleOwner) = map.onPause()
                    override fun onDestroy(owner: LifecycleOwner) = map.onDetach()
                })
            }
        },
        update = { it.renderer.update() },
    )
}
