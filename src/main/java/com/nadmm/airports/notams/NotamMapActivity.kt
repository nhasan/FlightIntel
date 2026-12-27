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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.ui.NoticePreviewIndicator
import com.nadmm.airports.ui.NoticeToolbar
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapCamera
import com.nadmm.airports.ui.map.MapControls
import com.nadmm.airports.utils.OsmMaps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint
import java.time.Instant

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
        OsmMaps.configure(this)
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

@OptIn(ExperimentalMaterial3Api::class)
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
        ModalBottomSheet(
            onDismissRequest = { notice = false },
            sheetState = rememberBottomSheetState(
                initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
        ) {
            Column(Modifier.fillMaxWidth().consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                request.preview?.let { NoticePreviewIndicator(NotamDisplay.previewLabel(it, zone, live)) }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp)) {
                    NotamContent(item, request.change, target.location, zone, request.preview ?: live)
                }
            }
        }
    }
}

/** Save the user's camera only. An untouched or recentered map fits the new window on rotation. */
private val mapSaver = Saver<FacilityMapState, DoubleArray>(
    save = { it.camera?.let { camera -> doubleArrayOf(camera.center.latitude, camera.center.longitude, camera.zoom) } },
    restore = { values ->
        FacilityMapState().apply { camera = MapCamera(GeoPoint(values[0], values[1]), values[2]) }
    },
)

@Composable
private fun NotamMap(
    item: NotamItem, target: NotamTarget, lookup: suspend (StatedReference) -> NotamReference?,
    showNotice: () -> Unit,
) {
    val owner = LocalLifecycleOwner.current
    val map = rememberSaveable(saver = mapSaver) { FacilityMapState() }
    var offlineHeight by remember { mutableIntStateOf(0) }
    val stated = remember(item) { NotamGeometry.statedReference(item.text) }
    var named by rememberSaveable { mutableStateOf<NotamReference?>(null) }
    var resolved by rememberSaveable { mutableStateOf(stated == null) }
    LaunchedEffect(stated) {
        if (stated != null && !resolved) {
            named = lookup(stated)
            resolved = true
        }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { context ->
                val airport = target.airport?.let { NotamReference(target.location, it, airport = true) }
                NotamMapView(context, owner, map, item, airport, stated, showNotice) { offlineHeight = it }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = NotamMapView::release,
            update = { it.show(map.fitRequest, resolved, named) },
        )
        MapControls(map::recenter, offlineHeight, "Recenter on NOTAM", "NOTAM map legend", { NotamLegend(it) })
    }
}
