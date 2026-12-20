package com.nadmm.airports.tfr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TfrRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    private val feed = """
        {"loaded":"2026-12-18T02:25:03Z","count":1,"tfrs":[{"notamId":"6/1234","name":"Test"}]}
    """.trimIndent()

    private fun load(force: Boolean = false, download: (File) -> Boolean) =
        TfrRepository.cachedList(folder.root, force, download)

    @Test fun sharesFreshFeedAndReplacesExpiredFeed() {
        val first = load { it.writeText(feed); true }
        assertEquals("6/1234", first?.entries?.single()?.notamId)
        val cached = load { error("Unexpected download") }
        assertEquals("6/1234", cached?.entries?.single()?.notamId)
        assertTrue(File(folder.root, "tfr.json").setLastModified(System.currentTimeMillis() - 301_000))
        val latest = load { it.writeText(feed.replace("6/1234", "6/5678")); true }
        assertEquals("6/5678", latest?.entries?.single()?.notamId)
    }

    @Test fun failedAndTruncatedRefreshLeaveGoodCacheIntact() {
        load { it.writeText(feed); true }
        assertNull(load(force = true) { false })
        assertNull(load(force = true) { it.writeText(feed.dropLast(1)); true })
        assertNull(load(force = true) { it.writeText("<html/>"); true })
        assertNull(load(force = true) { it.writeText(feed.replace("6/1234", " ")); true })
        assertNull(load(force = true) { it.writeText(feed.replace(":1,", ":2,")); true })
        assertNull(load(force = true) { it.writeText(feed.replace("2026-12-18", "2026-14-31")); true })
        assertEquals(feed, File(folder.root, "tfr.json").readText())
        assertEquals(listOf("tfr.json"), folder.root.list()?.toList())
    }

    @Test fun ignoresLegacyXmlAndRecoversFromACorruptCache() {
        val legacy = File(folder.root, "tfr.xml").apply { writeText("<TFRList/>") }
        File(folder.root, "tfr.json").writeText("""{"loaded":null,"count":0}""")
        val refreshed = load { it.writeText(feed); true }
        assertEquals("6/1234", refreshed?.entries?.single()?.notamId)
        assertEquals("<TFRList/>", legacy.readText())
    }

    @Test fun validEmptyRefreshClearsPreviousNotices() {
        load { it.writeText(feed); true }
        val empty = load(force = true) {
            it.writeText("""{"loaded":null,"count":0,"tfrs":[]}""")
            true
        }
        assertTrue(checkNotNull(empty).entries.isEmpty())
    }
}
