package com.nadmm.airports.tfr

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.ui.map.mapActionBounds
import com.nadmm.airports.utils.longitudeBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.osmdroid.util.GeoPoint

class TfrMapGeometryTest {
    private fun notice(id: String, start: Long = 0, end: Long = 500) = TfrRow(Tfr().apply {
        notamId = id
        activeTime = start
        expireTime = end
    })

    private fun box(row: TfrRow, from: Float = 0f, to: Float = 100f, end: Long? = null): TfrFootprint {
        val shape = TfrShape(DoubleArray(4), DoubleArray(4), expireTime = end)
        return TfrFootprint(row, shape).apply {
            floatArrayOf(from, to, to, from).copyInto(x)
            floatArrayOf(from, from, to, to).copyInto(y)
            updateBounds(1000f)
        }
    }

    @Test fun aSearchAfterPanningRefitsEvenWhenTheSameNoticesMatch() {
        val state = TfrMapState()
        val rows = listOf(notice("6/4159"), notice("6/4158"))
        assertEquals(rows.matchingText("6/415"), rows.matchingText("6/41"))
        val previous = state.fitRequest
        state.camera = TfrCamera(GeoPoint(45.0, -108.0), 6.0)
        state.pick = TfrPick(rows.map { TfrHit(it, listOf(box(it).shape)) }, 0.5f, 0.5f)
        state.reset()
        assertNull(state.pick)
        assertNull(state.camera)
        assertNotEquals(previous, state.fitRequest)
        val fitted = state.fitRequest
        state.reset()
        assertEquals(fitted, state.fitRequest)
    }

    @Test fun recenterClearsSelectionAndRefitsEvenWithoutAnEarlierPan() {
        val state = TfrMapState()
        val row = notice("1")
        state.pick = TfrPick(listOf(TfrHit(row, listOf(box(row).shape))), 0.3f, 0.7f)
        val previous = state.fitRequest
        state.reset(forceFit = true)
        assertNull(state.camera)
        assertNull(state.pick)
        assertNotEquals(previous, state.fitRequest)
    }

    @Test fun popupSpaceAvoidsTapButtonsAndScaleOnPhonesAndTablets() {
        val sizes = listOf(320 to 260, 412 to 506, 800 to 1050, 780 to 110, 720 to 196, 1000 to 620)
        for ([width, height] in sizes) {
            val viewport = Rect(0f, 0f, width.toFloat(), height.toFloat())
            val actions = mapActionBounds(viewport)
            for (x in listOf(0.1f, 0.45f, 0.5f, 0.9f)) for (y in listOf(0.05f, 0.35f, 0.7f, 0.95f)) {
                val room = tfrPopupBounds(viewport.width, viewport.height, actions, x, y)
                assertTrue(room.width in 200f..480f)
                assertTrue(room.height >= 60f)
                assertTrue(room.left >= 0 && room.right <= width)
                assertTrue(room.top >= 0 && room.bottom <= height - 36f)
                assertFalse(actions.overlaps(room))
                assertFalse(room.contains(Offset(x * width, y * height)))
            }
        }
    }

    @Test fun collectOverlapsOncePerNoticeWithActiveBeforeUpcoming() {
        val active = notice("1")
        val first = notice("2", 200)
        val last = notice("3", 300)
        val areas = listOf(box(last), box(active), box(active, 25f, 75f), box(first))
        assertEquals(listOf(active, first, last), areas.matchesAt(50f, 50f, 10f, 100).map { it.row })
        assertEquals(listOf(active, first, last), areas.matchesAt(0f, 50f, 10f, 100).map { it.row })
    }

    @Test fun popupOnlyUsesSchedulesOfAreasUnderTheTap() {
        val row = notice("1")
        val active = box(row, 10f, 40f, end = 150)
        val future = TfrFootprint(row, TfrShape(DoubleArray(4), DoubleArray(4), activeTime = 200)).apply {
            floatArrayOf(30f, 90f, 90f, 30f).copyInto(x)
            floatArrayOf(30f, 30f, 90f, 90f).copyInto(y)
            updateBounds(1000f)
        }
        row.tfr.shapes += listOf(active.shape, future.shape)
        assertEquals(TfrStatus.ACTIVE, row.timingAt(100).status)
        val areas = listOf(active, future, box(notice("2")))
        val hits = areas.matchesAt(50f, 50f, 1f, 100)
        assertEquals(listOf("2", "1"), hits.map { it.row.tfr.notamId })
        assertEquals(TfrTiming(TfrStatus.UPCOMING, 200, 500), hits.last().timingAt(100))
        assertEquals(listOf(future.shape), hits.last().shapes)
        val overlap = areas.matchesAt(35f, 35f, 1f, 100).first { it.row == row }
        assertEquals(listOf(active.shape, future.shape), overlap.shapes)
        assertEquals(TfrTiming(TfrStatus.ACTIVE, 0, 150), overlap.timingAt(100))
    }

    @Test fun ignoreExpiredNoticesAndExpiredParts() {
        val areas = listOf(box(notice("1", end = 100)), box(notice("2"), end = 100))
        assertTrue(areas.matchesAt(50f, 50f, 12f, 100).isEmpty())
    }

    @Test fun smallTargetUsesToleranceAndExactHitWins() {
        val tiny = notice("1")
        val other = notice("2")
        val areas = listOf(box(tiny, 10f, 10f), box(other, 15f, 20f))
        assertEquals(listOf(tiny), areas.matchesAt(11f, 11f, 10f, 100).map { it.row })
        assertEquals(listOf(other), areas.matchesAt(16f, 16f, 10f, 100).map { it.row })
        assertTrue(areas.matchesAt(29f, 29f, 10f, 100).isEmpty())
    }

    @Test fun tappingTheVisibleDotAlsoFindsTheLargerAreaBehindIt() {
        val outer = notice("1")
        val small = notice("2")
        val areas = listOf(box(outer), box(small, 50f, 51f))
        assertEquals(listOf(outer, small), areas.matchesAt(53f, 50f, 12f, 100, dotRadius = 4f).map { it.row })
        assertEquals(listOf(outer), areas.matchesAt(56f, 50f, 12f, 100, dotRadius = 4f).map { it.row })
    }

    @Test fun concaveCutoutIsOutsideThePublishedOutline() {
        val row = notice("1")
        val outline = TfrFootprint(row, TfrShape(DoubleArray(6), DoubleArray(6))).apply {
            floatArrayOf(0f, 100f, 100f, 40f, 40f, 0f).copyInto(x)
            floatArrayOf(0f, 0f, 40f, 40f, 100f, 100f).copyInto(y)
            updateBounds(1000f)
        }
        assertTrue(listOf(outline).matchesAt(75f, 75f, 10f, 100).isEmpty())
        assertTrue(listOf(outline).matchesAt(42f, 75f, 10f, 100).isEmpty())
        assertEquals(listOf(row), listOf(outline).matchesAt(15f, 75f, 10f, 100).map { it.row })
    }

    @Test fun wrappedFootprintDoesNotStretchAcrossTheWorld() {
        val area = box(notice("1"))
        floatArrayOf(995f, 5f, 5f, 995f).copyInto(area.x)
        area.updateBounds(1000f)
        assertTrue(listOf(area).matchesAt(500f, 50f, 8f, 100).isEmpty())
        assertEquals(1, listOf(area).matchesAt(999f, 50f, 8f, 100).size)
        assertEquals(145.0 to -65.0, longitudeBounds(listOf(-149.0, -65.0, 145.0)))
        assertEquals(-122.0 to -80.0, longitudeBounds(listOf(-80.0, -122.0)))
    }
}
