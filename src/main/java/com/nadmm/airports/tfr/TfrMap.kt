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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.utils.OsmMaps
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

/** One selection per notice, even when its areas overlap or have several altitude blocks. */
@Composable
internal fun TfrMap(
    activity: ActivityBase,
    rows: List<TfrRow>,
    airport: String?,
    location: Location?,
    selectedId: String?,
    select: (String?) -> Unit,
    open: (Tfr) -> Unit,
) {
    val mapped = remember(rows) { rows.filter { it.shapes.isNotEmpty() } }
    if (mapped.isEmpty()) {
        Text("No TFRs with mapped areas", Modifier.padding(16.dp))
        return
    }
    var showSelector by remember(mapped) { mutableStateOf(false) }
    val selected = mapped.firstOrNull { selectedId != null && it.tfr.notamId == selectedId } ?: mapped.first()

    if (showSelector) {
        AlertDialog(
            onDismissRequest = { showSelector = false },
            title = { Text("Select a TFR") },
            text = {
                val now by rememberTfrTime()
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(mapped) { row ->
                        TfrCard(activity, row, now) {
                            select(row.tfr.notamId)
                            showSelector = false
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSelector = false }) { Text("Close") }
            },
        )
    }
    Column(Modifier.fillMaxSize()) {
        TfrMapView(activity, selected, Modifier.weight(1f).fillMaxWidth(), mapped, airport, location)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (mapped.size > 1) {
                TextButton(onClick = { showSelector = true }) {
                    Text("${mapped.indexOf(selected) + 1} of ${mapped.size} mapped")
                    Icon(painterResource(R.drawable.ic_outline_arrow_drop_down_24), "Select TFR")
                }
            }
            TextButton(onClick = { open(selected.tfr) }) { Text("View details") }
        }
    }
}

/** The same interactive map surface for the list and a single restriction. */
@Composable
internal fun TfrMapView(
    activity: ActivityBase,
    selected: TfrRow,
    modifier: Modifier,
    rows: List<TfrRow> = listOf(selected),
    airport: String? = null,
    location: Location? = null,
) {
    key(rows, selected) {
        val owner = rememberLifecycleOwner()
        AndroidView(
            modifier = modifier,
            factory = { context ->
                OsmMaps.configure(context)
                val container = FrameLayout(context)
                val map = MapView(context)
                container.addView(map)
                OsmMaps.setUp(map)
                TfrMapRenderer(map, activity).draw(selected, rows, airport, location?.let(::GeoPoint))
                OsmMaps.showWhenOffline(map, owner)
                owner.lifecycle.addObserver(object : DefaultLifecycleObserver {
                    override fun onResume(owner: LifecycleOwner) = map.onResume()
                    override fun onPause(owner: LifecycleOwner) = map.onPause()
                    override fun onDestroy(owner: LifecycleOwner) = map.onDetach()
                })
                container
            },
        )
    }
}
