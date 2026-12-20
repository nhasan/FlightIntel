package com.nadmm.airports.tfr

import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TfrFiltersTest {
    private fun row(configure: Tfr.() -> Unit = {}) = TfrRow(Tfr().apply {
        state = "California"
        facility = "ZOA"
        facilityName = "Oakland"
        type = "Security"
        configure()
    })

    @Test fun statusCountsRespectOtherFiltersAndCountEachNoticeOnce() {
        val active = row {
            shapes += TfrShape(doubleArrayOf(), doubleArrayOf(), activeTime = 10)
            shapes += TfrShape(doubleArrayOf(), doubleArrayOf(), activeTime = 200)
        }
        val upcoming = row { activeTime = 200 }
        val uncertain = row { invalidTimes = true }
        val other = row { state = "Nevada" }
        val rows = listOf(
            active, other, upcoming, uncertain, row { expireTime = 100 },
            row { type = "VIP" }, row { facility = "ZLA" },
        )
        val selected = mapOf(
            TfrField.STATE to "California", TfrField.CENTER to "ZOA",
            TfrField.TYPE to "Security", TfrField.STATUS to TfrStatus.ACTIVE.name,
        )
        val filters = TfrFilters(rows, 100, selected)
        assertEquals(listOf(active), filters.visible)
        assertEquals(listOf(
            TfrChoice(null, "All", 3),
            TfrChoice("ACTIVE", "Active", 1),
            TfrChoice("UPCOMING", "Upcoming", 1),
        ), filters.choices(TfrField.STATUS))
        assertEquals(listOf(
            TfrChoice(null, "All", 2),
            TfrChoice("California", "California", 1),
            TfrChoice("Nevada", "Nevada", 1),
        ), filters.choices(TfrField.STATE))
        assertEquals(listOf(active, upcoming, uncertain),
            TfrFilters(rows, 100, selected - TfrField.STATUS).visible)
    }

    @Test fun sameNoticesMoveBetweenFiltersWithoutARefresh() {
        val changing = row {
            shapes += TfrShape(doubleArrayOf(), doubleArrayOf(), activeTime = 100, expireTime = 200)
            shapes += TfrShape(doubleArrayOf(), doubleArrayOf(), activeTime = 300, expireTime = 400)
        }
        val rows = listOf(changing)
        fun selected(now: Long, status: TfrStatus) =
            TfrFilters(rows, now, mapOf(TfrField.STATUS to status.name)).visible
        assertEquals(rows, selected(99, TfrStatus.UPCOMING))
        assertEquals(rows, selected(100, TfrStatus.ACTIVE))
        assertTrue(selected(100, TfrStatus.UPCOMING).isEmpty())
        assertEquals(rows, selected(200, TfrStatus.UPCOMING))
        assertEquals(rows, selected(300, TfrStatus.ACTIVE))
        assertTrue(TfrFilters(rows, 400, emptyMap()).visible.isEmpty())
    }

    @Test fun uncertainNoticesStayInAllWithoutTheirOwnFilterOrAStaleSelection() {
        val first = row { invalidTimes = true }
        val second = row { invalidTimes = true }
        val rows = listOf(first, row(), second)
        val filters = TfrFilters(rows, 100, mapOf(TfrField.STATUS to TfrStatus.CHECK.name))
        assertTrue(filters.selected.isEmpty())
        assertEquals(rows, filters.visible)
        assertEquals(listOf("All", "Active", "Upcoming"), filters.choices(TfrField.STATUS).map { it.label })
        assertEquals(listOf(rows[1]), TfrFilters(rows, 100, mapOf(TfrField.STATUS to "ACTIVE")).visible)
        assertEquals(rows, TfrFilters(rows, 100, emptyMap()).visible)
    }

    @Test fun absentSelectionsAndMissingFieldsKeepTheirLabelsAndCounts() {
        val rows = listOf(row(), row { facility = "Not"; type = null })
        val filters = TfrFilters(rows, 100, mapOf(TfrField.STATUS to TfrStatus.UPCOMING.name))
        assertTrue(filters.visible.isEmpty())
        assertTrue(TfrChoice("UPCOMING", "Upcoming", 0) in filters.choices(TfrField.STATUS))
        val saved = TfrFilters(rows, 100, mapOf(TfrField.STATE to "Oregon"))
        assertTrue(TfrChoice("Oregon", "Oregon", 0) in saved.choices(TfrField.STATE))
        val all = TfrFilters(rows, 100, emptyMap())
        assertEquals(listOf("All", "Oakland", "None"), all.choices(TfrField.CENTER).map { it.label })
        assertEquals("Unknown", all.label(TfrField.TYPE, ""))
    }
}
