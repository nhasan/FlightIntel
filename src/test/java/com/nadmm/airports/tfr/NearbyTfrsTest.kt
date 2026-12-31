package com.nadmm.airports.tfr

import com.nadmm.airports.notams.NotamChange
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

    @Test fun searchKeepsOnlyInRangeUnexpiredShapesInDistanceOrder() {
        val close = box(0.1, 0.2)
        val distant = box(2.0, 3.0)
        val nearby = notice(close, distant).apply { city = "Newport" }
        val second = notice(box(0.5, 0.6, expires = 200)).apply { city = "Newport" }
        val outside = notice(distant).apply { city = "Newport" }
        val data = TfrResults(listOf(second, outside, nearby), airport = search)
        val matches = data.rowsAt(100).matchingText("Newport")
        assertEquals(listOf(nearby, second), matches.map { it.tfr })
        assertEquals(listOf(close), matches.first().shapes)
        assertEquals(nearby, data.rowsAt(200).matchingText("Newport").single().tfr)
    }

    @Test fun includesCrossingEdgeWithEveryVertexOutside() {
        val hit = search.nearby(listOf(notice(box(0.5, 1.5)))).single()
        assertEquals(30.02, hit.distanceNm, 0.01)
        assertEquals(90.0, hit.bearing, 0.001)
    }

    @Test fun airportAndDeviceApplyTheirOwnMagneticCorrectionOnce() {
        val area = notice(box(0.5, 1.5))
        val entries = listOf(notice(box(0.7, 1.5)), area)
        val airport = TfrSearch(0.0, 0.0, declination = 15.0)
        val device = TfrSearch(0.0, 0.0, declination = -15.0)
        val nearby = airport.nearby(entries)
        val nationwide = TfrSearch.nationwide(entries, device)
        val expected = search.nearby(entries)
        assertEquals(expected.map { it.tfr }, nearby.map { it.tfr })
        assertEquals(expected.map { it.tfr }, nationwide.map { it.tfr })
        assertEquals(expected.map { it.distanceNm }, nearby.map { it.distanceNm })
        assertEquals(expected.map { it.distanceNm }, nationwide.map { it.nearby?.distanceNm })
        assertEquals(105.0, nearby.first().bearing, 0.001)
        assertEquals(75.0, requireNotNull(nationwide.first().nearby).bearing, 0.001)
        assertEquals("%.1f NM ESE".format(30.02), TfrRow(area, nearby.first()).distance)
        assertEquals("%.1f NM ENE".format(30.02), nationwide.first().distance)
    }

    @Test fun magneticBearingWrapsAcrossNorthAndCoverageHasNoDirection() {
        val north = TfrShape(
            doubleArrayOf(0.5, 0.5, 1.0, 1.0),
            doubleArrayOf(-0.1, 0.1, 0.1, -0.1),
        )
        val device = TfrSearch(0.0, 0.0, declination = -14.0)
        val rows = TfrSearch.nationwide(listOf(notice(north), notice(box(-0.1, 0.1))), device)
        assertEquals("Over your location", rows.first().distance)
        assertEquals(346.0, requireNotNull(rows.last().nearby).bearing, 0.001)
        assertTrue(rows.last().distance.orEmpty().endsWith(" NNW"))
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

    @Test fun nationwideSortsByClosestUnexpiredFootprintWithoutLimitingMapAreas() {
        val far = box(8.0, 9.0)
        val near = box(-6.0, -1.0)
        val multiple = notice(far, near, box(-1.0, 1.0, expires = 100)).apply { activeTime = 200 }
        val other = notice(box(2.0, 3.0))
        val expired = notice(near).apply { expireTime = 100 }
        val unmapped = notice()
        val rows = TfrSearch.nationwide(listOf(unmapped, other, expired, multiple), search, now = 100)
        assertEquals(listOf(multiple, other, unmapped), rows.map { it.tfr })
        assertEquals(listOf(far, near), rows.first().shapes)
        val closest = requireNotNull(rows.first().nearby)
        assertEquals(60.04, closest.distanceNm, 0.01)
        assertEquals(270.0, closest.bearing, 0.001)
        assertNull(rows.last().distance)
    }

    @Test fun cachedThenCurrentDevicePositionsReorderTheSameFeedAndLeaveAirportResultsAlone() {
        val west = notice(box(-0.1, 0.1)).apply { notamId = "1" }
        val east = notice(box(2.0, 3.0)).apply { notamId = "2" }
        val entries = listOf(east, west)
        val feed = TfrResults(entries, changes = mapOf("1" to NotamChange.NEW))
        assertNull(feed.rowsAt(100).first().distance)
        val cached = feed.withDevice(search)
        assertSame(west, cached.rowsAt(100).first().tfr)
        val fresh = cached.withDevice(TfrSearch(0.0, 2.5))
        assertSame(east, fresh.rowsAt(100).first().tfr)
        assertEquals(NotamChange.NEW, fresh.rowsAt(100).last().change)
        val airport = TfrResults(entries, airport = search)
        assertSame(airport, airport.withDevice(TfrSearch(0.0, 2.5)))
    }

    @Test fun aClockTickMovesTheDistanceToTheNextFootprintWithoutAnotherFix() {
        val changing = notice(box(-0.1, 0.1, expires = 100), box(1.0, 2.0))
        val other = notice(box(0.5, 0.6))
        val entries = listOf(changing, other)
        val nationwide = TfrResults(entries, device = search)
        val airport = TfrResults(entries, airport = search)
        assertEquals("Over your location", nationwide.rowsAt(99).first().distance)
        assertEquals(listOf(other, changing), nationwide.rowsAt(100).map { it.tfr })
        assertEquals(60.04, requireNotNull(nationwide.rowsAt(100).last().nearby).distanceNm, 0.01)
        assertEquals(listOf(changing, other), airport.rowsAt(99).map { it.tfr })
        assertEquals(listOf(other), airport.rowsAt(100).map { it.tfr })
    }

    @Test fun nearbyTimingIgnoresAnActiveAreaOutsideTheRadius() {
        val near = TfrShape(
            doubleArrayOf(-0.1, -0.1, 0.1, 0.1), doubleArrayOf(0.2, 0.3, 0.3, 0.2),
            activeTime = 200, expireTime = 300,
        )
        val tfr = notice(near, box(2.0, 3.0))
        val match = search.nearby(listOf(tfr), now = 100).single()
        assertEquals(TfrStatus.ACTIVE, TfrSearch.nationwide(listOf(tfr), search, 100).single().timingAt(100).status)
        assertEquals(TfrTiming(TfrStatus.UPCOMING, 200, 300), TfrRow(tfr, match).timingAt(100))
        assertTrue(search.nearby(listOf(tfr), now = 300).isEmpty())
    }

    @Test fun nationwideBreaksTiesByStatusThenFeedOrder() {
        val area = box(-1.0, 1.0)
        val upcoming = notice(area).apply { activeTime = 200 }
        val first = notice(area)
        val second = notice(area)
        val rows = TfrSearch.nationwide(listOf(upcoming, first, second), search, now = 100)
        assertEquals(listOf(first, second, upcoming), rows.map { it.tfr })
        assertTrue(rows.all { it.distance == "Over your location" })
    }

    @Test fun nationwideMeasuresAcrossHorizonAndDateLine() {
        val opposite = notice(box(179.8, -179.8))
        val horizon = notice(box(89.0, 91.0))
        val rows = TfrSearch.nationwide(listOf(opposite, horizon), search)
        assertEquals(89 * 60.04, requireNotNull(rows.first().nearby).distanceNm, 0.1)
        assertTrue(requireNotNull(rows.last().nearby).distanceNm > 10_700)
        val across = TfrSearch.nationwide(listOf(opposite), TfrSearch(0.0, 179.0)).single()
        assertEquals(48.03, requireNotNull(across.nearby).distanceNm, 0.01)
    }

    @Test fun unavailableLocationKeepsFeedOrderAndOmitsDistances() {
        val entries = listOf(notice(), notice(box(5.0, 6.0)), notice(box(-1.0, 1.0)))
        val expired = notice().apply { expireTime = 100 }
        val rows = TfrSearch.nationwide(entries + expired, device = null, now = 100)
        assertEquals(entries, rows.map { it.tfr })
        assertTrue(rows.all { it.distance == null })
    }
}
