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

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.ui.NoticePreviewIndicator
import com.nadmm.airports.ui.NoticeToolbar
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.map.MapBottomSheet
import com.nadmm.airports.ui.map.MapControls
import com.nadmm.airports.ui.map.rememberDetailMapState
import com.nadmm.airports.ui.rememberFeedback
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class NotamMapActivity : ActivityBase() {
    private var localTime by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val request = IntentCompat.getSerializableExtra(intent, EXTRA_NOTICE, NotamMapRequest::class.java)
        val item = request?.item()
        if (request == null || item == null || item.shapes.isEmpty()) {
            finish()
            return
        }
        setContent {
            FlightIntelTheme {
                NotamMapScreen(request, item, localTime, ::finish) { stated ->
                    withContext(Dispatchers.IO) {
                        stated.resolve(getDatabase(DatabaseManager.DB_FADDS))
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        localTime = prefShowLocalTime
    }

    companion object {
        private const val EXTRA_NOTICE = "NOTAM"
        internal fun intent(context: Context, request: NotamMapRequest): Intent =
            Intent(context, NotamMapActivity::class.java).putExtra(EXTRA_NOTICE, request)
    }
}

@Composable
private fun NotamMapScreen(
    request: NotamMapRequest, item: NotamItem, localTime: Boolean,
    back: () -> Unit, lookup: suspend (StatedReference) -> NotamReference?,
) {
    val target = request.target
    val live = Instant.ofEpochMilli(liveTimeMillis())
    val zone = target.displayZone(localTime)
    var notice by rememberSaveable { mutableStateOf(false) }
    val showNotice = { notice = true }
    Surface {
        Column(Modifier.fillMaxSize()) {
            NoticeToolbar(
                title = "NOTAM ${item.number}",
                subtitle = item.otherLocation ?: listOf(target.location, target.label)
                    .filter(String::isNotBlank).joinToString(NotamDisplay.SEPARATOR),
                age = request.savedAt?.let { NotamDisplay.subtitle("Saved", it, live) },
                navigate = back,
            ) {
                TextButton(onClick = showNotice) { Text("View notice") }
            }
            request.preview?.let { NoticePreviewIndicator(NotamDisplay.previewLabel(it, zone, live)) }
            NotamMap(item, target, lookup, showNotice)
        }
    }
    if (notice) {
        MapBottomSheet(onDismiss = { notice = false }) {
            request.preview?.let { NoticePreviewIndicator(NotamDisplay.previewLabel(it, zone, live)) }
            val feedback = rememberFeedback()
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp)) {
                NotamContent(item, request.change, target.location, zone, request.preview ?: live, feedback)
            }
            FeedbackHost(feedback)
        }
    }
}

@Composable
private fun NotamMap(
    item: NotamItem, target: NotamTarget, lookup: suspend (StatedReference) -> NotamReference?,
    showNotice: () -> Unit,
) {
    val map = rememberDetailMapState()
    val stated = remember(item) { NotamGeometry.statedReference(item.text) }
    var named by rememberSaveable { mutableStateOf<NotamReference?>(null) }
    var resolved by rememberSaveable { mutableStateOf(stated == null) }
    LaunchedEffect(stated) {
        if (stated != null && !resolved) {
            named = lookup(stated)
            resolved = true
        }
    }
    MapControls(
        recenter = map::recenter, recenterLabel = "Fit NOTAM and references",
        legendLabel = "NOTAM map legend", legend = { NotamLegend(it) },
        factory = { context ->
            val airport = target.airport?.let { NotamReference(target.location, it, airport = true) }
            NotamMapView(context, map, item, airport, stated, showNotice)
        },
        update = { it.show(resolved, named) },
    )
}
