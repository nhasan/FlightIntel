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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.ui.ActionMenu
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.FlightIntelPagerTabs
import com.nadmm.airports.ui.LoadingPlaceholder
import com.nadmm.airports.ui.MenuAction
import com.nadmm.airports.ui.NoticeMapPanes
import com.nadmm.airports.ui.RefreshProgressBar
import com.nadmm.airports.ui.ToolbarNavigationIcon
import com.nadmm.airports.ui.TooltipIconButton
import com.nadmm.airports.ui.copy
import com.nadmm.airports.ui.map.rememberDetailMapState
import com.nadmm.airports.ui.noticeTextWidth
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.rememberInitialLoad
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.ui.screenSideInsets
import com.nadmm.airports.ui.share
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TfrDetailsPage(
    activity: ActivityBase, id: String, feed: TfrListState, airport: String?, pick: TfrPick?,
    onBack: () -> Unit, retry: () -> Unit,
) {
    val notice = remember(id, feed.results) { feed.results?.notice(id) }
    val content by produceState<TfrDetailContent?>(null, notice) {
        value = notice?.let { withContext(Dispatchers.Default) { TfrDetailContent(it) } }
    }
    // Keep an unchanged notice composed while the replacement feed prepares its text. Tearing
    // down even for a single frame would lose the selected tab, camera and expanded sections.
    val details = content?.takeIf { it.tfr === notice || it.version == notice?.selectionVersion }
    var openedVersion by rememberSaveable(id) { mutableStateOf<String?>(null) }
    val initial = rememberInitialLoad(feed.loading && notice == null, id)
    if (details == null) {
        Column {
            DetailsBar(id, onBack)
            if (feed.preview != null) TfrPreviewBanner(activity, feed.now)
            feed.cachedAt?.let { TfrCacheWarning(activity, it, feed.loading, retry) }
            Box(Modifier.fillMaxSize().windowInsetsPadding(screenInsets), contentAlignment = Alignment.Center) {
                if (feed.loading || notice != null) {
                    LoadingPlaceholder(initial || notice != null, "Loading TFR $id…")
                } else Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(if (feed.failed) "TFR $id isn't available in saved data."
                        else "TFR $id is no longer in the current feed.")
                    if (feed.failed && feed.cachedAt == null) Button(onClick = retry) { Text("Retry") }
                    TextButton(onClick = onBack) { Text("Back to TFRs") }
                }
            }
        }
        return
    }
    val feedback = rememberFeedback()
    LaunchedEffect(details.version) {
        if (openedVersion != null && openedVersion != details.version) {
            feedback.show("This TFR changed. Review the updated notice.")
        }
        openedVersion = details.version
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val textWidth = if (details.tfr.shapes.isEmpty()) 0.dp else noticeTextWidth()
        // A revised notice can have different areas. Discard coordinates, indices and scroll from the old one.
        key(details.version) {
            DetailPages(
                activity, details, feed, remember(feed, pick, pick?.page, details, airport) {
                    feed.detailContext(details.tfr, airport, pick)
                }, textWidth, retry,
                onBack, { feedback.copy("TFR", it) }, { feedback.share("TFR", it) },
            )
        }
        FeedbackHost(feedback, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(screenInsets))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailPages(
    activity: ActivityBase, content: TfrDetailContent, feed: TfrListState, context: TfrDetailContext,
    textWidth: Dp, retry: () -> Unit, onBack: () -> Unit, onCopy: (String) -> Unit, onShare: (String) -> Unit,
) {
    val tfr = content.tfr
    val now = feed.now
    val hasMap = tfr.shapes.isNotEmpty()
    val split = textWidth > 0.dp
    // The text moves between a pager page and a pane. Its sections belong to this notice revision.
    var sections by rememberSerializable { mutableStateOf(TfrDetailSections()) }
    val map = rememberDetailMapState()
    val pager = rememberPagerState { if (hasMap) 2 else 1 }
    val scroll = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pastSummary by remember { derivedStateOf { scroll.firstVisibleItemIndex > 0 } }
    val behavior = TopAppBarDefaults.enterAlwaysScrollBehavior(canScroll = { !split && pager.settledPage == 0 })
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    var choices by rememberSaveable { mutableStateOf<IntArray?>(null) }
    fun showText(area: TfrArea) {
        selected = tfr.areas.indexOf(area)
        if (selected < 0) return
        scroll.requestScrollToItem(content.firstArea + selected)
        behavior.state.heightOffset = 0f
        if (!split) scope.launch { pager.animateScrollToPage(0) }
    }
    fun fit(area: TfrArea?) {
        selected = if (area == null) -1 else tfr.areas.indexOf(area)
        map.recenter()
    }

    val focused = tfr.areas.getOrNull(selected)
    val showMap = split || pager.currentPage == 1
    val subtitle = if (showMap || pastSummary) listOfNotNull(tfr.notamId, focused?.label?.takeIf { showMap })
        .joinToString(" · ") else null
    val text = @Composable {
        TfrDetailScreen(
            activity, content, now, scroll, context, onCopy, onShare,
            sections, onSectionsChange = { sections = it }, focused = focused.takeIf { split },
        ) { area ->
            fit(area)
            if (!split) scope.launch { pager.animateScrollToPage(1) }
        }
    }
    val detailMap = @Composable {
        TfrDetailMap(
            activity, remember(tfr) { TfrRow(tfr) }, now, map, focused,
            recenter = { fit(null) },
            onAreas = { areas ->
                when (areas.size) {
                    0 -> Unit
                    1 -> showText(areas.single())
                    else -> choices = areas.map(tfr.areas::indexOf).toIntArray()
                }
            },
        )
    }
    Column(Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection)) {
        DetailsBar(subtitle, onBack, behavior.takeUnless { showMap }) {
            content.text.original?.let { original ->
                OriginalMenu({ onCopy(original) }, { onShare(original) })
            }
        }
        if (hasMap && !split) {
            FlightIntelPagerTabs(pager, listOf("Text", "Map"), Modifier.windowInsetsPadding(screenSideInsets))
        }
        if (feed.preview != null) TfrPreviewBanner(activity, now)
        feed.cachedAt?.let { TfrCacheWarning(activity, it, feed.loading, retry) }
        Box(Modifier.fillMaxSize()) {
            if (split) {
                NoticeMapPanes(textWidth, text, detailMap)
            } else {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = pager.settledPage == 0,
                ) { page ->
                    if (page == 0) Box(Modifier.fillMaxSize().windowInsetsPadding(screenInsets)) { text() }
                    else detailMap()
                }
            }
            if (feed.loading) RefreshProgressBar()
        }
    }
    choices?.let { indices ->
        val dismiss = { choices = null }
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("Choose an area") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (i in indices) {
                        val area = tfr.areas.getOrNull(i) ?: continue
                        AreaChoice(activity, tfr, area, now) {
                            dismiss()
                            showText(area)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AreaChoice(activity: ActivityBase, tfr: Tfr, area: TfrArea, now: Long, choose: () -> Unit) {
    val schedules = remember(tfr, area) { tfr.schedules(area) }
    val timing = schedules.timingAt(now)
    ListItem(
        onClick = choose,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
            role = Role.Button
            onClick(label = "Show ${area.label} details", action = null)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        contentPadding = PaddingValues(vertical = 8.dp),
        supportingContent = {
            Column {
                TfrAreaFormat.formatAltitudeRange(area.minAltitude, area.maxAltitude)?.let { Text(it) }
                if (area.activeTime != null || area.expireTime != null) {
                    Text(TfrAreaFormat.period(activity, area.activeTime, area.expireTime))
                }
                schedules.label(activity, now)?.let { Text(it) }
            }
        },
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(area.label, style = MaterialTheme.typography.titleMedium)
            StatusBadge(timing.status, compact = true)
            CountdownBadge(timing, now, compact = true)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailsBar(
    id: String?, onBack: () -> Unit, behavior: TopAppBarScrollBehavior? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = { Text(stringResource(R.string.tfr_details)) },
        subtitle = { if (id != null) Text(id, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        scrollBehavior = behavior,
        navigationIcon = {
            ToolbarNavigationIcon(onClick = onBack)
        },
        actions = actions,
    )
}

@Composable
private fun OriginalMenu(copy: () -> Unit, share: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TooltipIconButton(R.drawable.ic_outline_more_vert_24, "More options") { open = true }
        ActionMenu(open, { open = false }) {
            listOf(
                MenuAction("Copy original text", R.drawable.ic_outline_content_copy_24, onClick = copy),
                MenuAction("Share original text", R.drawable.ic_outline_share_24, onClick = share),
            )
        }
    }
}
