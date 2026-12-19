package com.nadmm.airports.tfr

import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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

    @Test fun collectOverlapsOncePerNoticeWithActiveBeforeUpcoming() {
        val active = notice("1")
        val first = notice("2", 200)
        val last = notice("3", 300)
        val areas = listOf(box(last), box(active), box(active, 25f, 75f), box(first))
        assertEquals(listOf(active, first, last), areas.matchesAt(50f, 50f, 10f, 100))
        assertEquals(listOf(active, first, last), areas.matchesAt(0f, 50f, 10f, 100))
    }

    @Test fun ignoreExpiredNoticesAndExpiredParts() {
        val areas = listOf(box(notice("1", end = 100)), box(notice("2"), end = 100))
        assertTrue(areas.matchesAt(50f, 50f, 12f, 100).isEmpty())
    }

    @Test fun smallTargetUsesToleranceAndExactHitWins() {
        val tiny = notice("1")
        val other = notice("2")
        val areas = listOf(box(tiny, 10f, 10f), box(other, 15f, 20f))
        assertEquals(listOf(tiny), areas.matchesAt(11f, 11f, 10f, 100))
        assertEquals(listOf(other), areas.matchesAt(16f, 16f, 10f, 100))
        assertTrue(areas.matchesAt(29f, 29f, 10f, 100).isEmpty())
    }

    @Test fun tappingTheVisibleDotAlsoFindsTheLargerAreaBehindIt() {
        val outer = notice("1")
        val small = notice("2")
        val areas = listOf(box(outer), box(small, 50f, 51f))
        assertEquals(listOf(outer, small), areas.matchesAt(53f, 50f, 12f, 100, dotRadius = 4f))
        assertEquals(listOf(outer), areas.matchesAt(56f, 50f, 12f, 100, dotRadius = 4f))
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
        assertEquals(listOf(row), listOf(outline).matchesAt(15f, 75f, 10f, 100))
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
