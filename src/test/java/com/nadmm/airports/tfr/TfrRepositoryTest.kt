package com.nadmm.airports.tfr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json

class TfrRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val cache = TfrCache()
    private val saved get() = File(folder.root, "tfr.json")
    private val updatedAt = Instant.parse("2026-12-18T02:25:03Z").toEpochMilli()

    private val feed = """
        {"loaded":"2026-12-18T02:25:03Z","count":1,"tfrs":[{"notamId":"6/1234","name":"Test"}]}
    """.trimIndent()

    private val notice = """
        {"loaded":"2026-12-18T02:25:03Z","count":1,"tfrs":[
            {"notamId":"6/1234","text":"!FDC 6/1234 FDC AIRSPACE NOTICE...ACFT BLW 500 FT AGL"}
        ]}
    """.trimIndent()

    private fun load(force: Boolean = false, download: (File) -> Boolean) =
        runBlocking { cache.load(folder.root, force, download) }

    private fun restart() = runBlocking {
        TfrCache().load(folder.root, false) { throw AssertionError("Unexpected download") }
    }

    @Test fun sharesFreshFeedAndReplacesExpiredFeed() {
        val first = checkNotNull(load { it.writeText(feed); true })
        assertEquals("6/1234", first.list.entries.single().notamId)
        assertFalse(first.refreshFailed)
        val cached = checkNotNull(load { throw AssertionError("Unexpected download") })
        assertSame(first.list, cached.list)
        assertEquals("6/1234", cached.list.entries.single().notamId)
        assertFalse(cached.refreshFailed)
        assertTrue(saved.setLastModified(System.currentTimeMillis() - 301_000))
        val latest = checkNotNull(load { it.writeText(feed.replace("6/1234", "6/5678")); true })
        assertNotSame(first.list, latest.list)
        assertEquals("6/5678", latest.list.entries.single().notamId)
        assertFalse(latest.refreshFailed)
    }

    @Test fun headerListAndRefreshShareOneDownloadAndOneParsedFeed() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val finish = CountDownLatch(1)
        val header = async(Dispatchers.IO) {
            cache.load(folder.root, false) {
                started.complete(Unit)
                assertTrue(finish.await(5, TimeUnit.SECONDS))
                it.writeText(notice)
                true
            }
        }
        withTimeout(5_000) { started.await() }
        val list = async(start = CoroutineStart.UNDISPATCHED) {
            cache.load(folder.root, false) { error("Duplicate list download") }
        }
        val refresh = async(start = CoroutineStart.UNDISPATCHED) {
            cache.load(folder.root, true) { error("Duplicate refresh") }
        }
        finish.countDown()
        val loaded = checkNotNull(header.await())
        assertSame(loaded, list.await())
        assertSame(loaded, refresh.await())
        assertSame(loaded.list, cache.load(folder.root, false) { error("Unexpected retry") }?.list)
    }

    @Test fun olderResponseNeverRollsBackDataOrChangesItsAge() {
        val first = checkNotNull(load { it.writeText(feed); true })
        val modified = saved.lastModified()
        val older = checkNotNull(load(true) {
            it.writeText(notice.replace("2026-12-18", "2026-12-17"))
            true
        })
        assertTrue(older.refreshFailed)
        assertSame(first.list, older.list)
        assertEquals(modified, saved.lastModified())
        assertEquals(feed, saved.readText())
        val next = checkNotNull(load { it.writeText(notice); true })
        assertFalse(next.refreshFailed)
        assertEquals(notice, saved.readText())
    }

    @Test fun keepReadableRowsOnFailureButAllowAnEqualTimeCorrectionOrANewerSavedFeed() {
        val data = TfrListData(updatedAt = updatedAt)
        fun feed(time: Long, failed: Boolean) = TfrFeed(TfrList().apply { fetchTime = time }, failed)
        assertTrue(data.keepCurrent(feed(updatedAt - 1, false)))
        assertTrue(data.keepCurrent(feed(updatedAt, true)))
        assertFalse(data.keepCurrent(feed(updatedAt, false)))
        assertFalse(data.keepCurrent(feed(updatedAt + 1, true)))
        assertFalse(TfrListData().keepCurrent(feed(updatedAt, true)))
    }

    @Test fun preparesTheOriginalAndDecodedTextOncePerSavedFeed() {
        val first = checkNotNull(load { it.writeText(notice); true })
        val entry = first.list.entries.single()
        assertEquals("!FDC 6/1234 FDC AIRSPACE NOTICE...ACFT BLW 500 FT AGL", entry.text)
        assertEquals("AIRCRAFT BELOW 500 FEET ABOVE GROUND LEVEL", entry.decodedText)
        assertSame(entry.decodedText, TfrDetailText(entry).decoded)
        val index = entry.searchText
        val results = TfrResults(first.list.entries)
        for (time in listOf(updatedAt, updatedAt + 60_000, updatedAt + 7_200_000)) {
            val rows = results.rowsAt(time)
            assertSame(index, rows.single().tfr.searchText)
            assertEquals(rows, rows.matchingText("ACFT BLW"))
            assertEquals(rows, rows.matchingText("aircraft below"))
        }
        val cached = checkNotNull(load { throw AssertionError("Unexpected download") })
        assertSame(entry, cached.list.entries.single())
        assertSame(index, cached.list.entries.single().searchText)
        assertEquals(notice, saved.readText())
        val restarted = checkNotNull(restart())
        val restored = restarted.list.entries.single()
        assertNotSame(entry, restored)
        assertEquals(entry.decodedText, restored.decodedText)
        assertEquals(index, restored.searchText)
        assertEquals(entry.fingerprint(), restored.fingerprint())
    }

    @Test fun detailsUseTheSharedNoticeAndRestoreBothTextsFromCacheUsingOnlyTheId() {
        val entry = checkNotNull(load { it.writeText(notice); true }).list.entries.single()
        val route = TfrRoute.Details(requireNotNull(entry.notamId))
        assertSame(entry, TfrResults(listOf(entry)).notice(route.id))
        val encoded = Json.encodeToString(route)
        assertEquals("""{"id":"6/1234"}""", encoded)
        val restored = Json.decodeFromString<TfrRoute.Details>(encoded)
        val cache = restart()
        val copy = checkNotNull(TfrResults(checkNotNull(cache).list.entries).notice(restored.id))
        val details = TfrDetailContent(copy).text
        assertEquals(entry.text, details.original)
        assertEquals(entry.decodedText, details.decoded)
        assertEquals(entry.searchText, copy.searchText)
    }

    @Test fun anUnsuccessfulRefreshKeepsThePreparedFeedAndRetriesEvenWhenTheFileIsYoung() {
        val original = checkNotNull(load { it.writeText(notice); true })
        val modified = saved.lastModified()
        val fallback = checkNotNull(load(force = true) { it.writeText("{"); true })
        assertTrue(fallback.refreshFailed)
        assertSame(original.list, fallback.list)
        assertEquals(modified, saved.lastModified())
        assertEquals(notice, saved.readText())
        val next = checkNotNull(load { it.writeText(notice.replace("BLW", "ABV")); true })
        assertFalse(next.refreshFailed)
        assertNotSame(original.list, next.list)
        assertEquals(original.list.fetchTime, next.list.fetchTime)
        val rows = TfrResults(next.list.entries).rowsAt(updatedAt)
        assertEquals(rows, rows.matchingText("aircraft above"))
        assertTrue(rows.matchingText("aircraft below").isEmpty())
        assertTrue(original.list.entries.single().searchText.contains("aircraft below"))
        assertSame(next.list, checkNotNull(load { false }).list)
    }

    @Test fun replacingOrRemovingTheSavedFileInvalidatesTheMemoryCopy() {
        val first = checkNotNull(load { it.writeText(notice); true })
        val timestamp = saved.lastModified()
        saved.writeText(notice.replace("500", "1500"))
        assertTrue(saved.setLastModified(timestamp))
        val replaced = checkNotNull(load { throw AssertionError("Unexpected download") })
        assertNotSame(first.list, replaced.list)
        assertTrue("1500 feet" in replaced.list.entries.single().searchText)
        assertTrue(saved.delete())
        assertNull(load { false })
    }

    @Test fun searchUsesBothFormsOfTheSavedFeedAfterRefreshFailure() {
        saved.writeText("""
            {"loaded":"2026-12-18T02:25:03Z","count":1,"tfrs":[
                {"notamId":"6/1234","text":"SPECIAL SECURITY INSTRUCTIONS FOR ACFT"}
            ]}
        """.trimIndent())
        val fallback = checkNotNull(load(force = true) { false })
        val data = TfrListData(
            TfrResults(fallback.list.entries), failed = fallback.refreshFailed, updatedAt = fallback.list.fetchTime,
        )
        val state = TfrListState(data, null, updatedAt)
        val rows = requireNotNull(state.rows)
        assertEquals("6/1234", rows.matchingText("security instructions").single().tfr.notamId)
        assertEquals(rows, rows.matchingText("for acft"))
        assertEquals(rows, rows.matchingText("for aircraft"))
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
        checkFallback {
            it.writeText("""
                {"loaded":null,"count":2,"tfrs":[{"notamId":"1/1234"},{"notamId":" 1/1234 "}]}
            """.trimIndent())
            true
        }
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
