package com.nadmm.airports.tfr

import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyTfrsTest {
    private val search = TfrSearch(0.0, 0.0)

    private fun box(west: Double, east: Double, expires: Long? = null) = TfrShape(
        doubleArrayOf(-1.0, -1.0, 1.0, 1.0, -1.0),
        doubleArrayOf(west, east, east, west, west),
        expireTime = expires,
    )

    private fun notice(vararg areas: TfrShape) = Tfr().apply { shapes.addAll(areas) }

    @Test fun includesCrossingEdgeWithEveryVertexOutside() {
        val hit = search.nearby(listOf(notice(box(0.5, 1.5)))).single()
        assertEquals(30.02, hit.distanceNm, 0.01)
        assertEquals(90.0, hit.bearing, 0.001)
    }

    @Test fun includesBoundaryAtFiftyNauticalMilesButNothingBeyond() {
        val limit = Math.toDegrees(50 * 1852.0 / 6_371_008.8)
        val touches = notice(box(limit, 2.0))
        val outside = notice(box(limit + 0.00001, 2.0))
        assertEquals(touches, search.nearby(listOf(touches, outside)).single().tfr)
    }

    @Test fun insideAndOnEdgeAreZeroEvenWithDistantVertices() {
        val hits = search.nearby(listOf(notice(box(-2.0, 2.0)), notice(box(0.0, 3.0))))
        assertEquals(listOf(0.0, 0.0), hits.map { it.distanceNm })
    }

    @Test fun returnsOneResultPerNoticeWithOnlyMatchingAreasNearestFirst() {
        val near = box(-0.5, -0.2)
        val far = box(0.6, 1.2)
        val upcoming = notice(far).apply { activeTime = 200 }
        val active = notice(near, far, box(2.0, 3.0), box(-1.0, 1.0, expires = 99))
        val matches = search.nearby(listOf(upcoming, active), now = 100)
        assertEquals(listOf(active, upcoming), matches.map { it.tfr })
        assertEquals(listOf(near, far), matches.first().shapes)
        assertEquals(270.0, matches.first().bearing, 0.001)
    }

    @Test fun omitsExpiredAndUnmappedRestrictions() {
        val expired = notice(box(-1.0, 1.0)).apply { expireTime = 100 }
        val oldArea = notice(box(-1.0, 1.0, expires = 100))
        assertTrue(search.nearby(listOf(expired, oldArea, notice()), now = 100).isEmpty())
    }

    @Test fun handlesDateLineWithoutMatchingTheOppositeHemisphere() {
        val list = listOf(notice(box(179.8, -179.8)))
        assertTrue(search.nearby(list).isEmpty())
        assertEquals(0.0, TfrSearch(0.0, 179.9).nearby(list).single().distanceNm, 0.0)
    }
}
