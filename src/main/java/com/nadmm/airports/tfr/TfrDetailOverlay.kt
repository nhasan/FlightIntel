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

package com.nadmm.airports.tfr

import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.ui.map.actionBounds
import com.nadmm.airports.ui.map.mapLabelArea
import com.nadmm.airports.utils.OsmMaps
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection

/** Project and paint the complete notice. Only the current frame's visible labels receive taps. */
internal class TfrDetailOverlay(
    map: MapView,
    private val activity: ActivityBase,
    row: TfrRow,
    private val symbols: TfrDetailRenderer,
    private val onAreas: (List<TfrArea>) -> Unit,
) : TfrMapOverlay(map) {
    private val tfr = row.tfr
    private val footprints = row.shapes.map { TfrFootprint(row, it) }
    private val outlines = footprints.detailOutlines()
    private val schedules = footprints.associate { it.shape to it.schedules }
    private val labels = TfrMapLabels.place(outlines.flatMap { group -> group.blocks.map { it.shape } })
        .map(::Label)
    private val visible = ArrayList<Label>(labels.size)
    private val title = tfr.mapTitle(tfr.formatTimeRange(activity))
    private var titleLayout: TextLayoutResult? = null
    private var titleBounds: Rect? = null
    private val margin = 12 * density
    private val zoomPadding = 48 * density
    private var measuredWidth = 0
    private var styles = emptyMap<TfrDetailOutline, TfrDetailStyle>()
    private var displayedTime: Long? = null
    var focused: TfrArea? = null
        private set

    private class Label(val position: TfrMapLabels.Label) {
        val areas = position.shapes.linkedAreas()
        var text = AnnotatedString("")
        var layout: TextLayoutResult? = null
        var status = TfrStatus.ACTIVE
        var anchor = Offset.Zero
        var bounds = Rect.Zero
    }

    /** Keep geographic anchors and unchanged text layouts through clock and focus updates. */
    fun update(now: Long, area: TfrArea?) {
        if (displayedTime == now && focused === area) return
        displayedTime = now
        focused = area
        val statuses = schedules.mapValues { it.value.timingAt(now).status }
        styles = outlines.associateWith { it.style(statuses, area) }
        for (label in labels) {
            label.status = label.position.shapes.minOf { statuses.getValue(it) }
            val text = label.position.sections(statuses, area) { shape ->
                shape.mapTimes(activity, tfr, schedules.getValue(shape), now)
            }.mapText()
            if (label.text != text) {
                label.text = text
                label.layout = null
            }
        }
        map.invalidate()
    }

    private fun measureTitle(safe: Rect) {
        val width = (safe.width - 2 * zoomPadding).toInt().coerceAtLeast(1)
        if (width == measuredWidth) return
        measuredWidth = width
        titleLayout = title.takeIf { it.isNotEmpty() }?.let { symbols.measure(it, width) }
        for (label in labels) label.layout = null
    }

    fun fitPadding(): Int {
        measureTitle(OsmMaps.safeArea(map))
        val titleHeight = (titleLayout?.size?.height ?: 0) + 2 * margin
        return minOf(maxOf(zoomPadding, titleHeight).toInt(), minOf(map.width, map.height) / 3)
    }

    override fun drawMap(scope: DrawScope, projection: Projection) {
        for ([outline, style] in styles) {
            val area = outline.footprint
            area.project(projection)
            if (area.right < 0 || area.left > projection.width ||
                area.bottom < 0 || area.top > projection.height) continue
            symbols.drawArea(scope, area, style)
        }

        val safe = OsmMaps.safeArea(map)
        measureTitle(safe)
        val halo = symbols.haloWidth
        val buttons = map.actionBounds().inflate(halo)
        titleBounds = titleLayout?.let {
            val width = it.size.width
            val left = safe.left + if (safe.width > safe.height && width + 2 * margin <= safe.width / 2) margin
                else (safe.width - width) / 2
            Rect(left, margin, left + width, margin + it.size.height)
        }
        visible.clear()
        for (label in labels) {
            if (label.text.isEmpty()) continue
            val anchor = projection.project(label.position.latitude, label.position.longitude)
            if (anchor !in safe) continue
            val text = label.layout ?: symbols.measure(label.text, measuredWidth).also { label.layout = it }
            label.anchor = anchor
            val w = text.size.width / 2f
            val h = text.size.height / 2f
            label.bounds = Rect(anchor.x - w, anchor.y - h, anchor.x + w, anchor.y + h)
            visible.add(label)
        }
        val available = Rect(
            safe.left + margin, margin, safe.right - margin, safe.mapLabelArea(density).bottom - halo,
        )
        val boxes = TfrMapLabels.layout(
            visible.map { it.bounds }, safe, available, titleBounds?.inflate(halo), buttons, halo, margin,
        )
        visible.forEachIndexed { index, label ->
            val box = boxes[index]
            label.bounds = box
            symbols.drawLeader(scope, label.anchor, box.leaderEnd(label.anchor), label.status)
        }
        titleLayout?.let { symbols.drawLabel(scope, it, checkNotNull(titleBounds).topLeft) }
        for (label in visible) {
            symbols.drawLabel(scope, checkNotNull(label.layout), label.bounds.topLeft, label.status)
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val point = Offset(e.x, e.y)
        if (point in map.actionBounds() || titleBounds?.contains(point) == true) return false
        val label = visible.lastOrNull { point in it.bounds }
        val matches = label?.areas ?: run {
            val projection = map.projection
            for (area in footprints) area.project(projection)
            footprints.areasAt(e.x, e.y, 8 * density)
        }
        if (matches.isEmpty()) return false
        onAreas(matches)
        return true
    }
}
