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
        <TFRList count="1" timestamp="2026-12-18T02:25:03Z">
          <TFR><NID>6/1234</NID><NAME>Test</NAME></TFR>
        </TFRList>
    """.trimIndent()

    private fun load(force: Boolean = false, download: (File) -> Boolean) =
        TfrRepository.cachedList(folder.root, force, download)

    @Test fun sharesFreshFeedAndReplacesExpiredFeed() {
        val first = load { it.writeText(feed); true }
        assertEquals("6/1234", first?.entries?.single()?.notamId)
        val cached = load { error("Unexpected download") }
        assertEquals("6/1234", cached?.entries?.single()?.notamId)
        assertTrue(File(folder.root, "tfr.xml").setLastModified(System.currentTimeMillis() - 301_000))
        val latest = load { it.writeText(feed.replace("6/1234", "6/5678")); true }
        assertEquals("6/5678", latest?.entries?.single()?.notamId)
    }

    @Test fun failedAndTruncatedRefreshLeaveGoodCacheIntact() {
        load { it.writeText(feed); true }
        assertNull(load(force = true) { false })
        assertNull(load(force = true) { it.writeText(feed.substringBefore("</TFRList>")); true })
        assertNull(load(force = true) { it.writeText("<html/>"); true })
        assertEquals(feed, File(folder.root, "tfr.xml").readText())
    }

    @Test fun validEmptyRefreshClearsPreviousNotices() {
        load { it.writeText(feed); true }
        val empty = load(force = true) {
            it.writeText("""<TFRList count="0" timestamp="2026-12-18T02:30:03Z"/>""")
            true
        }
        assertTrue(checkNotNull(empty).entries.isEmpty())
    }
}
