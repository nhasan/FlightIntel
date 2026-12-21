/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.scratchpad

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * FileProvider keeps each authority's roots from its first use, so a scratch
 * pad shared while shared storage is unavailable must not use the authority
 * that serves external PDFs and checklists.
 */
class ScratchPadFileProviderTest {
    private val res = File("src/main/res/xml")

    private fun elements(file: File, tag: String? = null): List<Element> {
        val root = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(file).documentElement
        val nodes = if (tag == null) root.childNodes else root.getElementsByTagName(tag)
        return (0 until nodes.length).map(nodes::item).filterIsInstance<Element>()
    }

    private fun Element.android(name: String) =
        getAttributeNS("http://schemas.android.com/apk/res/android", name)

    @Test
    fun scratchPadSharesFromTheCacheUnderItsOwnAuthority() {
        val providers = elements(File("src/main/AndroidManifest.xml"), "provider").mapNotNull { provider ->
            val paths = elements(provider, "meta-data")
                .singleOrNull { it.android("name") == "android.support.FILE_PROVIDER_PATHS" }
                ?: return@mapNotNull null
            provider.android("authorities") to paths.android("resource").removePrefix("@xml/")
        }.toMap()
        assertEquals("scratchpad_paths", providers[ScratchPadFileProvider.AUTHORITY])
        assertEquals("filepaths", providers["com.nadmm.airports.fileprovider"])
        assertEquals(
            listOf("cache-path" to "shared/"),
            elements(res.resolve("scratchpad_paths.xml")).map { it.tagName to it.getAttribute("path") },
        )
        assertEquals(
            setOf("external-files-path"),
            elements(res.resolve("filepaths.xml")).map { it.tagName }.toSet(),
        )
    }

    private fun elements(parent: Element, tag: String): List<Element> {
        val nodes = parent.getElementsByTagName(tag)
        return (0 until nodes.length).map(nodes::item).filterIsInstance<Element>()
    }
}
