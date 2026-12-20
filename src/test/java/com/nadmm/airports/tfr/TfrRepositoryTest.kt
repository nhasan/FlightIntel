package com.nadmm.airports.tfr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CancellationException

class TfrRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val cache = TfrCache()
    private val saved get() = File(folder.root, "tfr.json")
    private val updatedAt = Instant.parse("2026-12-18T02:25:03Z").toEpochMilli()

    private val feed = """
        {"loaded":"2026-12-18T02:25:03Z","count":1,"tfrs":[{"notamId":"6/1234","name":"Test"}]}
    """.trimIndent()

    private fun load(force: Boolean = false, download: (File) -> Boolean) =
        cache.load(folder.root, force, download)

    @Test fun sharesFreshFeedAndReplacesExpiredFeed() {
        val first = checkNotNull(load { it.writeText(feed); true })
        assertEquals("6/1234", first.list.entries.single().notamId)
        assertFalse(first.refreshFailed)
        val cached = checkNotNull(load { throw AssertionError("Unexpected download") })
        assertEquals("6/1234", cached.list.entries.single().notamId)
        assertFalse(cached.refreshFailed)
        assertTrue(saved.setLastModified(System.currentTimeMillis() - 301_000))
        val latest = checkNotNull(load { it.writeText(feed.replace("6/1234", "6/5678")); true })
        assertEquals("6/5678", latest.list.entries.single().notamId)
        assertFalse(latest.refreshFailed)
    }

    @Test fun searchUsesOriginalTextFromTheSavedFeedAfterRefreshFailure() {
        saved.writeText("""
            {"loaded":"2026-12-18T02:25:03Z","count":1,"tfrs":[
                {"notamId":"6/1234","text":"SPECIAL SECURITY INSTRUCTIONS"}
            ]}
        """.trimIndent())
        val fallback = checkNotNull(load(force = true) { false })
        val data = TfrListData(
            TfrResults(fallback.list.entries), failed = fallback.refreshFailed, updatedAt = fallback.list.fetchTime,
        )
        val state = TfrListState(data, null, updatedAt)
        val rows = requireNotNull(state.rows)
        assertEquals("6/1234", rows.matchingText("security instructions").single().tfr.notamId)
        assertTrue(rows.matchingText("unknown").isEmpty())
        assertEquals(updatedAt, state.cachedAt)
    }

    @Test fun failedAndTruncatedRefreshReturnTheUnmodifiedSavedFeed() {
        load { it.writeText(feed); true }
        val modified = saved.lastModified()
        fun checkFallback(download: (File) -> Boolean) {
            val result = checkNotNull(load(force = true, download))
            assertTrue(result.refreshFailed)
            assertEquals("6/1234", result.list.entries.single().notamId)
            assertEquals(updatedAt, result.list.fetchTime)
            assertEquals(modified, saved.lastModified())
            assertEquals(feed, saved.readText())
            assertEquals(listOf("tfr.json"), folder.root.list()?.toList())
        }
        checkFallback { false }
        checkFallback { it.writeText("{"); throw IOException("Connection lost") }
        checkFallback { it.writeText(feed.dropLast(1)); true }
        checkFallback { it.writeText("<html/>"); true }
        checkFallback { it.writeText(feed.replace("6/1234", " ")); true }
        checkFallback { it.writeText(feed.replace(":1,", ":2,")); true }
        checkFallback { it.writeText(feed.replace("2026-12-18", "2026-14-31")); true }
    }

    @Test fun coldStartUsesExpiredCacheAndChecksAirportAtTheCurrentTime() {
        saved.writeText("""
            {"loaded":"2026-12-18T02:25:03Z","count":1,"tfrs":[{
                "notamId":"6/1234","expires":"2026-12-18T04:00:00Z",
                "shapes":[{"points":[[38.1,-77.1],[38.2,-77.0],[38.0,-76.9]]}]
            }]}
        """.trimIndent())
        assertTrue(saved.setLastModified(System.currentTimeMillis() - 301_000))
        val fallback = checkNotNull(load { false })
        assertTrue(fallback.refreshFailed)
        val airport = TfrSearch(38.1, -77.0)
        val expiry = Instant.parse("2026-12-18T04:00:00Z").toEpochMilli()
        assertEquals(NearbyTfrSummary(1, updatedAt), fallback.nearby(airport, expiry - 1))
        assertEquals(NearbyTfrSummary(0, updatedAt), fallback.nearby(airport, expiry))
        assertEquals(NearbyTfrSummary(0, updatedAt), fallback.nearby(TfrSearch(0.0, 0.0), expiry - 1))
    }

    @Test fun failedManualRefreshRetriesAcrossScreensUntilSuccess() {
        load { it.writeText(feed); true }
        assertTrue(checkNotNull(load(force = true) { false }).refreshFailed)
        assertTrue(checkNotNull(load { false }).refreshFailed)
        val fresh = checkNotNull(load { it.writeText(feed.replace("6/1234", "6/5678")); true })
        assertFalse(fresh.refreshFailed)
        assertEquals("6/5678", fresh.list.entries.single().notamId)
        assertEquals(NearbyTfrSummary(0), fresh.nearby(TfrSearch(0.0, 0.0)))
        assertFalse(checkNotNull(load { throw AssertionError("Unexpected download") }).refreshFailed)
    }

    @Test fun offlineWithNoReadableFeedIsNotAnEmptyResult() {
        assertNull(load { false })
        saved.writeText(feed.dropLast(1))
        assertNull(load { throw IOException("Connection lost") })
        assertNull(load { it.writeText("<html/>"); true })
        assertEquals(feed.dropLast(1), saved.readText())
    }

    @Test fun cancellationCleansUpWithoutReportingARefreshFailure() {
        load { it.writeText(feed); true }
        assertThrows(CancellationException::class.java) {
            load(force = true) { it.writeText("{"); throw CancellationException() }
        }
        assertEquals(feed, saved.readText())
        assertEquals(listOf("tfr.json"), folder.root.list()?.toList())
    }

    @Test fun ignoresLegacyXmlAndRecoversFromACorruptCache() {
        val legacy = File(folder.root, "tfr.xml").apply { writeText("<TFRList/>") }
        File(folder.root, "tfr.json").writeText("""{"loaded":null,"count":0}""")
        val refreshed = load { it.writeText(feed); true }
        assertEquals("6/1234", refreshed?.list?.entries?.single()?.notamId)
        assertEquals("<TFRList/>", legacy.readText())
    }

    @Test fun validEmptyRefreshClearsPreviousNotices() {
        load { it.writeText(feed); true }
        val empty = load(force = true) {
            it.writeText("""{"loaded":null,"count":0,"tfrs":[]}""")
            true
        }
        assertFalse(checkNotNull(empty).refreshFailed)
        assertTrue(empty.list.entries.isEmpty())
        val fallback = checkNotNull(load(force = true) { false })
        assertTrue(fallback.refreshFailed)
        assertTrue(fallback.list.entries.isEmpty())
        assertEquals(saved.lastModified(), fallback.list.fetchTime)
    }
}
